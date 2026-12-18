package com.saqoula.tv.diagnostics

import android.content.Context
import android.content.pm.ApplicationInfo
import android.content.pm.PackageManager
import android.media.MediaCodecList
import com.saqoula.tv.BuildConfig
import com.saqoula.tv.alerts.Alarms
import com.saqoula.tv.alerts.MatchAlerts
import com.saqoula.tv.alerts.SaqoulaNotifications
import com.saqoula.tv.data.DataCache
import com.saqoula.tv.data.IptvSource
import com.saqoula.tv.data.IptvSources
import com.saqoula.tv.data.MediaLibrary
import com.saqoula.tv.data.SeedRepository
import com.saqoula.tv.image.ImageDiskCache
import com.saqoula.tv.update.UpdateStatus
import com.saqoula.tv.update.Updater
import java.io.File
import java.net.HttpURLConnection
import java.net.InetAddress
import java.net.URL
import java.security.MessageDigest
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withPermit
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject

/**
 * 0.60.0 — محرّك «فحص النظام»: كل التشييكات اللي التطبيق محتاجها في مكان واحد.
 *
 * بيتشغّل من شاشة «فحص النظام» (الدرج + الإعدادات)، وبيبلّغ عن كل عنصر لوحده
 * وهو بيرجع مش في الآخر، عشان الشاشة تعرض النتيجة أول ما تيجي.
 *
 * التشييكات:
 *  1. الإنترنت: تحليل DNS + طلب صغير فعلي (زمن كل واحدة).
 *  2. روابط البيانات: كل ملف JSON منشور — زمن الاستجابة، حجم الرد، سليم ولا لأ
 *     (بيتحلل فعلًا بـJSONArray/JSONObject)، وعدد العناصر.
 *  3. التخزين: الكتابة على filesDir، كاش البيانات، كاش الصور، فهرس IPTV.
 *  4. إذن مجلد الوسائط (SAF): المجلد محفوظ وإذنه لسه ساري.
 *  5. المشغل: تواجد ExoPlayer وإصداره، وديكودر HLS (+ H.264).
 *  6. قوائم IPTV: عدد المصادر وحالة كل واحد وآخر تحديث.
 *  7. التنبيهات: إذن الإشعارات + المنبّه الدقيق + عدد التنبيهات المجدولة.
 *  8. التحديث الذاتي: بصمة توقيع الحزمة (ثابتة ولا اتغيّرت) وهل فيه نسخة أحدث.
 *
 * 3 فحوصات في نفس الوقت كحد أقصى — نفس منطق NetGate على جهاز برام 1 جيجا.
 * أي فشل شبكة أو JSON بيتكتب في [ErrorLog] كمان.
 */
object Diagnostics {

    /** نفس مصدر طبقة البيانات اللي التطبيق بيقرا منه. */
    const val BASE_URL = "https://raw.githubusercontent.com/Abu3obida10/Saqoula-TV/main/docs/data/"

    private const val TIMEOUT_MS = 7_000
    private const val CONCURRENCY = 3
    private const val REPORT_DIR = "reports"
    private const val PREFS = "saqoula_diagnostics"
    private const val KEY_SIGNATURE = "signature"

    const val GROUP_NET = "الشبكة"
    const val GROUP_DATA = "روابط البيانات"
    const val GROUP_STORE = "التخزين"
    const val GROUP_MEDIA = "الوسائط"
    const val GROUP_PLAYER = "المشغل"
    const val GROUP_IPTV = "قوائم IPTV"
    const val GROUP_ALERTS = "التنبيهات"
    const val GROUP_UPDATE = "التحديث الذاتي"

    /** حالة عنصر واحد في الفحص. */
    enum class State { PENDING, OK, WARN, FAIL }

    /** نتيجة فحص عنصر واحد. */
    data class Item(
        val id: String,
        val group: String,
        val title: String,
        val state: State,
        val detail: String,
    )

    data class Slot(val id: String, val title: String)

    data class Group(val title: String, val slots: List<Slot>)

    private data class Probe(val id: String, val title: String, val file: String)

    private data class Reply(
        val code: Int,
        val body: String?,
        val bytes: Int,
        val ms: Long,
        val error: String?,
    )

    /** روابط طبقة البيانات اللي بتتفحص — نفس الملفات اللي التطبيق بيقراها فعلًا. */
    private val probes = listOf(
        Probe("d_matches", "المباريات (matches)", "matches.json"),
        Probe("d_fixtures", "كل المباريات (fixtures)", "fixtures.json"),
        Probe("d_standings", "الترتيب (standings)", "standings.json"),
        Probe("d_scorers_index", "فهرس الهدافين (scorers_index)", "scorers_index.json"),
        Probe("d_game_details", "تفاصيل المباريات (game_details)", "game_details.json"),
        Probe("d_channels", "القنوات (channels)", "channels.json"),
        Probe("d_news", "الأخبار (news)", "news.json"),
        Probe("d_reciters", "فهرس القرآن (reciters)", "reciters.json"),
        Probe("d_radios", "الإذاعات (radios)", "radios.json"),
        Probe("d_h2h", "المواجهات (h2h)", "h2h.json"),
        Probe("d_match_stats", "إحصاءات المباراة (match_stats)", "match_stats.json"),
        Probe("d_live_ticks", "التحديث الحي (live_ticks)", "live_ticks.json"),
        Probe("d_waaz", "الإنشاء والابتهالات (waaz)", "waaz.json"),
        Probe("d_sources", "المصادر (sources)", "sources.json"),
    )

    /**
     * خريطة الفحص زي ما الشاشة بتعرضها من الأول: كل جروب وعناصره بالترتيب،
     * وكل عنصر ليه id ثابت بيتحدّث لما نتيجته تيجي (والـIPTV بيزوّد عناصر باسم كل مصدر).
     */
    fun plan(): List<Group> {
        val dataSlots = probes.map { Slot(it.id, it.title) } +
            Slot("d_team", "بيانات الفريق (team_<club>)") +
            Slot("d_athkar", "الأذكار (من داخل التطبيق)")
        return listOf(
            Group(
                GROUP_NET,
                listOf(Slot("net", "الإنترنت (DNS + اتصال)")),
            ),
            Group(GROUP_DATA, dataSlots),
            Group(
                GROUP_STORE,
                listOf(
                    Slot("store_write", "الكتابة على مساحة التطبيق"),
                    Slot("store_data", "كاش البيانات"),
                    Slot("store_images", "كاش الصور"),
                    Slot("store_iptv", "فهرس IPTV"),
                ),
            ),
            Group(GROUP_MEDIA, listOf(Slot("saf", "إذن مجلد الوسائط (SAF)"))),
            Group(
                GROUP_PLAYER,
                listOf(
                    Slot("player_engine", "محرّك المشغل (ExoPlayer)"),
                    Slot("player_hls", "ديكودر HLS"),
                ),
            ),
            Group(GROUP_IPTV, listOf(Slot("iptv", "قوائم IPTV"))),
            Group(GROUP_ALERTS, listOf(Slot("alerts", "الإشعارات والمنبّه الدقيق"))),
            Group(
                GROUP_UPDATE,
                listOf(
                    Slot("update_sign", "توقيع الحزمة"),
                    Slot("update_new", "نسخة أحدث"),
                ),
            ),
        )
    }

    /**
     * بيعمل الفحص كله ويبعت كل نتيجة أول ما تخلص عن طريق [onItem].
     * بيتنادى من الـmain thread (النتايج بترجع عليه)، والشغل التقيل جوه IO.
     */
    suspend fun run(context: Context, onItem: (Item) -> Unit) = coroutineScope {
        val gate = Semaphore(CONCURRENCY)

        fun fire(id: String, group: String, title: String, block: suspend () -> Item) {
            launch {
                onItem(gate.withPermit { safe(id, group, title) { block() } })
            }
        }

        fun fireMany(id: String, group: String, title: String, block: suspend () -> List<Item>) {
            launch {
                val items = runCatching { gate.withPermit { block() } }.getOrElse { error ->
                    listOf(failed(id, group, title, error))
                }
                items.forEach(onItem)
            }
        }

        fire("net", GROUP_NET, "الإنترنت (DNS + اتصال)") { checkNetwork() }

        probes.forEach { probe ->
            fire(probe.id, GROUP_DATA, probe.title) { probeFile(probe.id, probe.title, probe.file) }
        }
        fire("d_team", GROUP_DATA, "بيانات الفريق (team_<club>)") { checkTeam(context) }
        fire("d_athkar", GROUP_DATA, "الأذكار (من داخل التطبيق)") { checkAthkar(context) }

        fire("store_write", GROUP_STORE, "الكتابة على مساحة التطبيق") { checkWritable(context) }
        fire("store_data", GROUP_STORE, "كاش البيانات") { checkDataCache() }
        fire("store_images", GROUP_STORE, "كاش الصور") { checkImageCache() }
        fire("store_iptv", GROUP_STORE, "فهرس IPTV") { checkIptvIndex(context) }

        fire("saf", GROUP_MEDIA, "إذن مجلد الوسائط (SAF)") { checkMedia(context) }

        fire("player_engine", GROUP_PLAYER, "محرّك المشغل (ExoPlayer)") { checkPlayer() }
        fire("player_hls", GROUP_PLAYER, "ديكودر HLS") { checkHls() }

        fireMany("iptv", GROUP_IPTV, "قوائم IPTV") { checkIptv(context) }

        fire("alerts", GROUP_ALERTS, "الإشعارات والمنبّه الدقيق") { checkAlerts(context) }

        fireMany("update", GROUP_UPDATE, "التحديث الذاتي") { checkUpdate(context) }
    }

    /** تقرير نصي كامل — بيتحفظ في ملف وبيتنسخ على الحافظة. */
    fun reportText(
        items: List<Item>,
        startedAt: Long,
        finishedAt: Long,
        logLines: List<String>,
        slowScreens: List<PerfWatchdog.SlowScreen> = emptyList(),
    ): String {
        val start = if (startedAt > 0L) startedAt else System.currentTimeMillis()
        val end = if (finishedAt > 0L) finishedAt else System.currentTimeMillis()
        val ok = items.count { it.state == State.OK }
        val warn = items.count { it.state == State.WARN }
        val fail = items.count { it.state == State.FAIL }
        val pending = items.count { it.state == State.PENDING }
        val seconds = String.format(Locale.US, "%.1f", (end - start) / 1000.0)

        return buildString {
            appendLine("تقرير فحص النظام — Espi TV ${BuildConfig.VERSION_NAME} (${BuildConfig.VERSION_CODE})")
            appendLine("${stamp(start)} • استغرق $seconds ثانية")
            appendLine("النتيجة: $ok ✅ • $warn ⚠️ • $fail ❌" + if (pending > 0) " • $pending لسه" else "")
            if (slowScreens.isNotEmpty()) {
                val top = slowScreens.first()
                appendLine("⚠️ تنبيه أداء: أبطأ شاشة ${top.screen} وقفت ${PerfWatchdog.formatMs(top.maxMs)}")
            }
            appendLine()
            var group = ""
            items.forEach { item ->
                if (item.group != group) {
                    group = item.group
                    appendLine("[$group]")
                }
                appendLine("${icon(item.state)} ${item.title}: ${item.detail.ifBlank { "مش متاح" }}")
            }
            appendLine()
            appendLine("--- أبطء شاشات ---")
            if (slowScreens.isEmpty()) {
                appendLine("مفيش تجميد مسجل (الحد ${PerfWatchdog.STALL_MS} مللي)")
            } else {
                slowScreens.forEach { screen ->
                    appendLine(
                        "${screen.screen}: ${screen.count} تجميد • أقصى ${PerfWatchdog.formatMs(screen.maxMs)}" +
                            " • إجمالي ${PerfWatchdog.formatMs(screen.totalMs)}",
                    )
                }
            }
            appendLine()
            appendLine("--- سجل الفحص والأخطاء (آخر ${logLines.size} سطر) ---")
            if (logLines.isEmpty()) appendLine("مفيش أخطاء مسجلة") else logLines.forEach { appendLine(it) }
            appendLine()
            appendLine("الجهاز: ${android.os.Build.MANUFACTURER} ${android.os.Build.MODEL} • أندرويد ${android.os.Build.VERSION.RELEASE}")
        }
    }

    /** بيكتب التقرير في filesDir/reports/diag-<وقت>.txt ويرجّع مساره الكامل. */
    fun saveReport(context: Context, text: String): String? = runCatching {
        val dir = File(context.filesDir, REPORT_DIR)
        if (!dir.isDirectory) dir.mkdirs()
        val name = "diag-" + SimpleDateFormat("yyyyMMdd-HHmm", Locale.US).format(Date()) + ".txt"
        val target = File(dir, name)
        target.writeText(text)
        target.absolutePath
    }.getOrNull()

    // -------------------------------------------------------------- الإنترنت

    private suspend fun checkNetwork(): Item = withContext(Dispatchers.IO) {
        val dnsStart = System.currentTimeMillis()
        val addresses = runCatching { InetAddress.getAllByName("raw.githubusercontent.com") }.getOrNull()
        val dnsMs = System.currentTimeMillis() - dnsStart
        if (addresses.isNullOrEmpty()) {
            ErrorLog.network("raw.githubusercontent.com", "فشل تحليل DNS")
            return@withContext Item(
                "net", GROUP_NET, "الإنترنت (DNS + اتصال)", State.FAIL,
                "DNS فشل بعد $dnsMs مللي — مفيش نت أو الاسم مش بيتحل",
            )
        }
        val reply = httpGet(BASE_URL + "meta.json")
        when {
            reply.body != null -> Item(
                "net", GROUP_NET, "الإنترنت (DNS + اتصال)", State.OK,
                "DNS $dnsMs مللي • اتصال ${reply.ms} مللي • ${addresses.size} عنوان",
            )
            reply.code > 0 -> {
                ErrorLog.network(BASE_URL + "meta.json", "الاتصال رد ${reply.code}")
                Item(
                    "net", GROUP_NET, "الإنترنت (DNS + اتصال)", State.WARN,
                    "DNS تمام بعد $dnsMs مللي بس السيرفر رد ${reply.code}",
                )
            }
            else -> {
                ErrorLog.network(BASE_URL + "meta.json", "الاتصال فشل: ${reply.error}")
                Item(
                    "net", GROUP_NET, "الإنترنت (DNS + اتصال)", State.FAIL,
                    "DNS تمام بعد $dnsMs مللي بس الاتصال فشل (${reply.error})",
                )
            }
        }
    }

    // --------------------------------------------------------- روابط البيانات

    private suspend fun probeFile(id: String, title: String, file: String): Item =
        withContext(Dispatchers.IO) {
            val url = BASE_URL + file
            val reply = httpGet(url)
            val body = reply.body
            if (body == null) {
                val reason = reply.error ?: ("HTTP " + reply.code)
                ErrorLog.network(url, "فشل تحميل $file: $reason")
                return@withContext Item(
                    id, GROUP_DATA, title, State.FAIL,
                    "فشل بعد ${reply.ms} مللي — $reason",
                )
            }
            val counted = runCatching { countJson(body) }
            counted.fold(
                onSuccess = { count ->
                    Item(
                        id, GROUP_DATA, title, State.OK,
                        "${reply.ms} مللي • ${bytesText(reply.bytes.toLong())} • $count ${countUnit(body)}",
                    )
                },
                onFailure = { error ->
                    ErrorLog.json(url, "الرد مش JSON سليم: ${error.message}")
                    Item(
                        id, GROUP_DATA, title, State.FAIL,
                        "الرد مش JSON سليم • ${bytesText(reply.bytes.toLong())}",
                    )
                },
            )
        }

    private suspend fun checkTeam(context: Context): Item = withContext(Dispatchers.IO) {
        val clubId = runCatching { SeedRepository.matches(context).firstOrNull()?.clubId }
            .getOrNull()
            ?.takeIf { it.isNotBlank() }
            ?: "madrid"
        probeFile("d_team", "بيانات الفريق (team_$clubId)", "team_$clubId.json")
    }

    private suspend fun checkAthkar(context: Context): Item = withContext(Dispatchers.IO) {
        val text = runCatching {
            context.assets.open("athkar.json").bufferedReader().use { it.readText() }
        }.getOrNull()
        if (text == null) {
            ErrorLog.json("assets/athkar.json", "ملف الأذكار مش موجود جوه التطبيق")
            return@withContext Item(
                "d_athkar", GROUP_DATA, "الأذكار (من داخل التطبيق)", State.FAIL,
                "ملف athkar.json مش موجود في الحزمة",
            )
        }
        val counted = runCatching { countJson(text) }
        counted.fold(
            onSuccess = { count ->
                Item(
                    "d_athkar", GROUP_DATA, "الأذكار (من داخل التطبيق)", State.OK,
                    "من الحزمة • ${bytesText(text.length.toLong())} • $count ${countUnit(text)}",
                )
            },
            onFailure = {
                Item(
                    "d_athkar", GROUP_DATA, "الأذكار (من داخل التطبيق)", State.FAIL,
                    "ملف الأذكار تالف • ${bytesText(text.length.toLong())}",
                )
            },
        )
    }

    // --------------------------------------------------------------- التخزين

    private suspend fun checkWritable(context: Context): Item = withContext(Dispatchers.IO) {
        val probe = File(context.filesDir, "diag-probe.tmp")
        val writable = runCatching {
            probe.writeText("ok")
            val read = probe.readText()
            probe.delete()
            read == "ok"
        }.getOrDefault(false)
        if (!writable) {
            ErrorLog.log("STORE", "ملفات التطبيق مش قابلة للكتابة")
            Item(
                "store_write", GROUP_STORE, "الكتابة على مساحة التطبيق", State.FAIL,
                "مش قادر أكتب في filesDir — الكاش والصور مش هيشتغلوا",
            )
        } else {
            Item(
                "store_write", GROUP_STORE, "الكتابة على مساحة التطبيق", State.OK,
                "تمام • فاضي ${bytesText(context.filesDir.usableSpace)}",
            )
        }
    }

    private suspend fun checkDataCache(): Item = withContext(Dispatchers.IO) {
        val bytes = DataCache.sizeBytes()
        val files = DataCache.fileCount()
        Item(
            "store_data", GROUP_STORE, "كاش البيانات",
            if (bytes > 0L) State.OK else State.WARN,
            if (bytes > 0L) "${bytesText(bytes)} • $files ملف" else "فاضي — أول تحميل لسه ماحصلش",
        )
    }

    private suspend fun checkImageCache(): Item = withContext(Dispatchers.IO) {
        val bytes = ImageDiskCache.sizeBytes()
        val files = ImageDiskCache.fileCount()
        Item(
            "store_images", GROUP_STORE, "كاش الصور",
            if (bytes > 0L) State.OK else State.WARN,
            if (bytes > 0L) "${bytesText(bytes)} • $files صورة" else "فاضي — مفيش شعارات محفوظة",
        )
    }

    private suspend fun checkIptvIndex(context: Context): Item = withContext(Dispatchers.IO) {
        val root = File(context.filesDir, "iptv-index")
        val bytes = dirSize(root)
        val folders = runCatching {
            root.listFiles()?.count { it.isDirectory } ?: 0
        }.getOrDefault(0)
        Item(
            "store_iptv", GROUP_STORE, "فهرس IPTV",
            if (bytes > 0L) State.OK else State.WARN,
            if (bytes > 0L) {
                "${bytesText(bytes)} • $folders مصدر"
            } else {
                "مفيش فهرس على الجهاز — ضيف قائمة من IPTV"
            },
        )
    }

    // ---------------------------------------------------------------- الوسائط

    private suspend fun checkMedia(context: Context): Item = withContext(Dispatchers.IO) {
        val folder = MediaLibrary.savedFolder(context)
        val name = MediaLibrary.savedName(context)
        if (folder == null) {
            return@withContext Item(
                "saf", GROUP_MEDIA, "إذن مجلد الوسائط (SAF)", State.WARN,
                "مفيش مجلد مختار — اختاره من قسم «الوسائط»",
            )
        }
        val persisted = runCatching {
            context.contentResolver.persistedUriPermissions.any { it.uri == folder && it.isReadPermission }
        }.getOrDefault(false)
        if (persisted) {
            Item(
                "saf", GROUP_MEDIA, "إذن مجلد الوسائط (SAF)", State.OK,
                "الإذن ساري على ${name ?: "المجلد المختار"}",
            )
        } else {
            ErrorLog.log("SAF", "إذن المجلد اتسحب: ${name ?: folder}")
            Item(
                "saf", GROUP_MEDIA, "إذن مجلد الوسائط (SAF)", State.FAIL,
                "المجلد محفوظ بس إذنه اتسحب — اختَر المجلد تاني",
            )
        }
    }

    // ---------------------------------------------------------------- المشغل

    private suspend fun checkPlayer(): Item = withContext(Dispatchers.IO) {
        val present = runCatching { Class.forName("androidx.media3.exoplayer.ExoPlayer") }.isSuccess
        val version = media3Version()
        if (!present) {
            ErrorLog.log("PLAYER", "كلاس ExoPlayer مش موجود في الحزمة")
            Item(
                "player_engine", GROUP_PLAYER, "محرّك المشغل (ExoPlayer)", State.FAIL,
                "ExoPlayer مش موجود — IPTV والوسائط مش هيشتغلوا",
            )
        } else {
            Item(
                "player_engine", GROUP_PLAYER, "محرّك المشغل (ExoPlayer)", State.OK,
                if (version != null) "موجود • إصدار $version" else "موجود",
            )
        }
    }

    private suspend fun checkHls(): Item = withContext(Dispatchers.IO) {
        val hls = runCatching { Class.forName("androidx.media3.exoplayer.hls.HlsMediaSource") }.isSuccess
        val avc = runCatching {
            MediaCodecList(MediaCodecList.REGULAR_CODECS).codecInfos.any { info ->
                !info.isEncoder && info.supportedTypes.any { it.equals("video/avc", ignoreCase = true) }
            }
        }.getOrDefault(false)
        when {
            !hls -> Item(
                "player_hls", GROUP_PLAYER, "ديكودر HLS", State.FAIL,
                "إضافة HLS مش في الحزمة — قنوات IPTV مش هتفتح",
            )
            !avc -> Item(
                "player_hls", GROUP_PLAYER, "ديكودر HLS", State.WARN,
                "HLS موجود بس مفيش ديكودر H.264 على الجهاز",
            )
            else -> Item(
                "player_hls", GROUP_PLAYER, "ديكودر HLS", State.OK,
                "HLS متاح + ديكودر H.264 موجود",
            )
        }
    }

    // ------------------------------------------------------------------ IPTV

    private suspend fun checkIptv(context: Context): List<Item> = withContext(Dispatchers.IO) {
        val sources = runCatching { IptvSources.list(context) }.getOrElse { emptyList() }
        if (sources.isEmpty()) {
            return@withContext listOf(
                Item(
                    "iptv", GROUP_IPTV, "قوائم IPTV", State.WARN,
                    "مفيش قوائم مضافة — ضيف قائمة من قسم IPTV",
                ),
            )
        }
        val working = sources.count { it.total > 0 }
        val broken = sources.size - working
        val items = mutableListOf<Item>()
        items += Item(
            "iptv", GROUP_IPTV, "قوائم IPTV",
            if (broken == 0) State.OK else State.WARN,
            "${sources.size} مصدر • $working شغال" + if (broken > 0) " • $broken فيه مشكلة" else "",
        )
        sources.forEach { source ->
            items += iptvItem(source)
        }
        items
    }

    private fun iptvItem(source: IptvSource): Item {
        val id = "iptv:${source.id}"
        val title = "${source.slot}. ${source.name} (${source.kind.label})"
        val updated = if (source.builtAtMs > 0L) "آخر تحديث ${timeText(source.builtAtMs)}" else "لسه ماتبنتش"
        val expired = source.expiresAtMs > 0L && source.expiresAtMs < System.currentTimeMillis()
        val status = source.remoteStatus?.trim().orEmpty()
        val statusBad = status.isNotEmpty() && !status.equals("Active", ignoreCase = true)
        val detail = buildString {
            append("${source.total} قناة • ${source.groupCount} جروب • $updated")
            if (statusBad) append(" • الحساب: $status")
            if (expired) append(" • الاشتراك منتهي")
        }
        val state = when {
            source.total <= 0 -> State.FAIL
            statusBad || expired -> State.WARN
            else -> State.OK
        }
        if (source.total <= 0) {
            ErrorLog.log("IPTV", "فهرس فاضي للمصدر ${source.name}")
        }
        return Item(id, GROUP_IPTV, title, state, detail)
    }

    // ------------------------------------------------------------- التنبيهات

    private suspend fun checkAlerts(context: Context): Item = withContext(Dispatchers.IO) {
        val posted = runCatching { SaqoulaNotifications.canPost(context) }.getOrDefault(false)
        val exact = runCatching { Alarms.exactAllowed(context) }.getOrDefault(false)
        val scheduled = runCatching { MatchAlerts.count(context) }.getOrDefault(0)
        val detail = buildString {
            append("الإشعارات: ").append(if (posted) "مفعّلة" else "مقفولة")
            append(" • المنبّه الدقيق: ").append(if (exact) "مسموح" else "ممنوع")
            append(" • $scheduled تنبيه مجدول")
        }
        when {
            !posted -> {
                ErrorLog.log("ALERTS", "إذن الإشعارات مقفول من النظام")
                Item("alerts", GROUP_ALERTS, "الإشعارات والمنبّه الدقيق", State.FAIL, detail)
            }
            !exact -> Item("alerts", GROUP_ALERTS, "الإشعارات والمنبّه الدقيق", State.WARN, detail)
            else -> Item("alerts", GROUP_ALERTS, "الإشعارات والمنبّه الدقيق", State.OK, detail)
        }
    }

    // -------------------------------------------------------- التحديث الذاتي

    private suspend fun checkUpdate(context: Context): List<Item> = withContext(Dispatchers.IO) {
        val items = mutableListOf<Item>()
        val fingerprint = signatureFingerprint(context)
        val prefs = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
        val stored = prefs.getString(KEY_SIGNATURE, null)
        val debug = (context.applicationInfo.flags and ApplicationInfo.FLAG_DEBUGGABLE) != 0
        when {
            fingerprint == null -> {
                ErrorLog.log("UPDATE", "مقدرتش أقرا توقيع الحزمة")
                items += Item(
                    "update_sign", GROUP_UPDATE, "توقيع الحزمة", State.WARN,
                    "مقدرتش أقرا التوقيع من الحزمة",
                )
            }
            stored == null -> {
                prefs.edit().putString(KEY_SIGNATURE, fingerprint).apply()
                items += Item(
                    "update_sign", GROUP_UPDATE, "توقيع الحزمة", State.OK,
                    "بصمة ${fingerprint.take(12)}… (اتحفظت للمقارنة)",
                )
            }
            stored == fingerprint -> items += Item(
                "update_sign", GROUP_UPDATE, "توقيع الحزمة", State.OK,
                "زي آخر مرة • ${fingerprint.take(12)}…" + if (debug) " • نسخة تجريبية" else "",
            )
            else -> {
                ErrorLog.log("UPDATE", "بصمة التوقيع اتغيّرت: ${fingerprint.take(12)}…")
                items += Item(
                    "update_sign", GROUP_UPDATE, "توقيع الحزمة", State.FAIL,
                    "التوقيع اتغيّر عن آخر مرة — التحديث الذاتي مش هيثبت فوق النسخة الحالية",
                )
            }
        }

        val status = runCatching { Updater.check(context) }.getOrNull()
        items += when (status) {
            is UpdateStatus.Available -> Item(
                "update_new", GROUP_UPDATE, "نسخة أحدث", State.WARN,
                "فيه ${status.info.versionName} — نزّلها من الإعدادات",
            )
            is UpdateStatus.Failed -> Item(
                "update_new", GROUP_UPDATE, "نسخة أحدث", State.WARN,
                "فحص GitHub فشل: ${status.message}",
            )
            null -> Item(
                "update_new", GROUP_UPDATE, "نسخة أحدث", State.WARN,
                "فحص GitHub فشل — جرّب تاني",
            )
            else -> Item(
                "update_new", GROUP_UPDATE, "نسخة أحدث", State.OK,
                "إنت على ${BuildConfig.VERSION_NAME} (${BuildConfig.VERSION_CODE}) — مفيش أحدث",
            )
        }
        items
    }

    // ------------------------------------------------------------------ مساعدات

    private suspend fun safe(id: String, group: String, title: String, block: suspend () -> Item): Item =
        runCatching { block() }.getOrElse { error -> failed(id, group, title, error) }

    private fun failed(id: String, group: String, title: String, error: Throwable): Item {
        ErrorLog.log("CHECK", "$title: ${error.javaClass.simpleName}: ${error.message}")
        return Item(
            id, group, title, State.FAIL,
            "الفحص نفسه وقع (${error.javaClass.simpleName})",
        )
    }

    private fun httpGet(link: String): Reply {
        val start = System.currentTimeMillis()
        var connection: HttpURLConnection? = null
        return try {
            connection = (URL(link).openConnection() as HttpURLConnection).apply {
                requestMethod = "GET"
                connectTimeout = TIMEOUT_MS
                readTimeout = TIMEOUT_MS
                setRequestProperty("Cache-Control", "no-cache")
                setRequestProperty("User-Agent", "SaqoulaTV-Diagnostics")
            }
            val code = connection.responseCode
            val ms = System.currentTimeMillis() - start
            if (code !in 200..299) {
                Reply(code, null, 0, ms, "HTTP $code")
            } else {
                val body = connection.inputStream.bufferedReader().use { it.readText() }
                Reply(
                    code = code,
                    body = body,
                    bytes = body.toByteArray(Charsets.UTF_8).size,
                    ms = System.currentTimeMillis() - start,
                    error = null,
                )
            }
        } catch (error: Exception) {
            Reply(0, null, 0, System.currentTimeMillis() - start, error.javaClass.simpleName)
        } finally {
            runCatching { connection?.disconnect() }
        }
    }

    /** بيحلّل الرد فعلًا ويرجّع عدد العناصر (مصفوفة) أو عدد المفاتيح (كائن). */
    private fun countJson(body: String): Int {
        val text = body.trim()
        return when {
            text.startsWith("[") -> JSONArray(text).length()
            text.startsWith("{") -> JSONObject(text).length()
            else -> throw IllegalArgumentException("الرد مش JSON")
        }
    }

    private fun countUnit(body: String): String =
        if (body.trim().startsWith("[")) "عنصر" else "مفتاح"

    private fun media3Version(): String? = runCatching {
        val field = Class.forName("androidx.media3.common.MediaLibraryInfo").getDeclaredField("VERSION")
        field.isAccessible = true
        (field.get(null) as? String)?.takeIf { it.isNotBlank() }
    }.getOrNull()

    @Suppress("DEPRECATION")
    private fun signatureFingerprint(context: Context): String? = runCatching {
        val info = context.packageManager.getPackageInfo(
            context.packageName,
            PackageManager.GET_SIGNING_CERTIFICATES,
        )
        val signers = info.signingInfo?.apkContentsSigners
        if (signers.isNullOrEmpty()) return@runCatching null
        val digest = MessageDigest.getInstance("SHA-256").digest(signers[0].toByteArray())
        digest.joinToString(separator = "") { byte -> String.format(Locale.US, "%02x", byte) }
    }.getOrNull()

    private fun dirSize(dir: File): Long = runCatching {
        if (!dir.exists()) 0L else dir.walkTopDown().filter { it.isFile }.sumOf { it.length() }
    }.getOrDefault(0L)

    private fun bytesText(bytes: Long): String = when {
        bytes <= 0L -> "0"
        bytes < 1024L -> "$bytes بايت"
        bytes < 1024L * 1024L -> "${bytes / 1024L} ك.ب"
        else -> String.format(Locale.US, "%.1f م.ب", bytes / (1024.0 * 1024.0))
    }

    private fun timeText(millis: Long): String = runCatching {
        SimpleDateFormat("d MMM HH:mm", Locale.US).format(Date(millis))
    }.getOrDefault("مش متاح")

    private fun stamp(millis: Long): String = runCatching {
        SimpleDateFormat("d MMM yyyy HH:mm", Locale.US).format(Date(millis))
    }.getOrDefault("مش متاح")

    private fun icon(state: State): String = when (state) {
        State.OK -> "✅"
        State.WARN -> "⚠️"
        State.FAIL -> "❌"
        State.PENDING -> "⏳"
    }
}
