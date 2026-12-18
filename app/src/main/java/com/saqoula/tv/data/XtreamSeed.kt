package com.saqoula.tv.data

import android.content.Context
import android.util.Log
import java.util.Locale
import org.json.JSONArray
import org.json.JSONObject

/**
 * زرع حسابات Xtream المبدئية — 0.69.0.
 *
 * `assets/xtream_seed.json` فيه array من `{name, host, username, password}`.
 * بيتقرا **على أول تشغيل بس** (المفتاح `xtream_seed_v1`)، وكل حساب:
 *
 *  1) لو موجود في السجل بنفس السيرفر واسم المستخدم — ما يتضافش تاني (ويكون شغال
 *     لو عنده فهرس، ولو بلا فهرس بنفهره بكلمة السر اللي في الـseed).
 *  2) وإلا بيتجرب بـ[XtreamProbe] على **الشكلين**: `http://` و`https://`، وسواء
 *     السيرفر مكتوب لوحده أو مع `/player_api.php` (بنتطّف المسار قبل التجربة).
 *  3) اللي ينجح بيتحفظ بالطريقة العادية ([IptvSources.addXtream] — كلمة السر
 *     AES-GCM في [SecretVault] + فهرس على القرص) ويتفهرس بـ[XtreamSource.index].
 *  4) اللي يفشل بيتسجل سببه في اللوج والتقرير، والتطبيق بيكمل.
 *
 * **الفلاج مش بيتكتب غير لما حساب واحد على الأقل ينجح** — فلو النت مقفول أو
 * السيرفرات ما ردتش وقت أول فتح، الزرع بيتعاد في كل فتح لحد ما ينجح، والعملية
 * اليدوية ([seedNow]) تشتغل من زرار في شاشة القوايم في أي وقت.
 *
 * التقرير (كل حساب: نجح/فشل + السبب + عدد القنوات) بيتحفظ على الجهاز وبيتعرض
 * في سطر واحد: «6 حسابات مبدئية · جربت X · نجح Y · فشل Z».
 */
object XtreamSeed {

    private const val TAG = "SaqoulaSeed"
    private const val PREFS = "saqoula_iptv_seed"
    private const val KEY_DONE = "xtream_seed_v1"
    private const val KEY_TOTAL = "xtream_seed_v1_total"
    private const val KEY_ATTEMPTED = "xtream_seed_v1_attempted"
    private const val KEY_OK = "xtream_seed_v1_ok"
    private const val KEY_FAILED = "xtream_seed_v1_failed"
    private const val KEY_AT = "xtream_seed_v1_at"
    private const val KEY_RESULTS = "xtream_seed_v1_results"
    private const val ASSET = "xtream_seed.json"

    private val lock = Any()

    /** الزرع شغال دلوقتي. */
    @Volatile
    var running: Boolean = false
        private set

    /** نتيجة حساب واحد في التقرير. */
    data class AccountOutcome(
        val name: String,
        val host: String,
        val working: Boolean,
        val existing: Boolean,
        val channels: Int,
        val reason: String?,
    )

    /** نتيجة عملية الزرع كاملة. */
    data class Report(
        val total: Int,
        val attempted: Int,
        val ok: Int,
        val failed: Int,
        val atMs: Long,
        val outcomes: List<AccountOutcome>,
    ) {
        val line: String
            get() = "$total حسابات مبدئية · جربت $attempted · نجح $ok · فشل $failed"
    }

    private data class Seed(
        val name: String,
        val host: String,
        val user: String,
        val password: String,
    )

    private fun prefs(context: Context) = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)

    /** التقرير الأخير، أو null لو الزرع ما اشتغلش خالص على الجهاز ده. */
    fun report(context: Context): Report? {
        val prefs = prefs(context)
        val at = prefs.getLong(KEY_AT, 0L)
        if (at <= 0L) return null
        val outcomes = ArrayList<AccountOutcome>()
        runCatching {
            val array = JSONArray(prefs.getString(KEY_RESULTS, "[]") ?: "[]")
            for (index in 0 until array.length()) {
                val item = array.optJSONObject(index) ?: continue
                outcomes.add(
                    AccountOutcome(
                        name = item.optString("name"),
                        host = item.optString("host"),
                        working = item.optBoolean("ok", false),
                        existing = item.optBoolean("existing", false),
                        channels = item.optInt("channels", 0),
                        reason = item.optString("reason").ifBlank { null },
                    ),
                )
            }
        }
        return Report(
            total = prefs.getInt(KEY_TOTAL, 0),
            attempted = prefs.getInt(KEY_ATTEMPTED, 0),
            ok = prefs.getInt(KEY_OK, 0),
            failed = prefs.getInt(KEY_FAILED, 0),
            atMs = at,
            outcomes = outcomes,
        )
    }

    /** السطر الصغير في شاشة القوايم: «6 حسابات مبدئية · جربت 6 · نجح 4 · فشل 2». */
    fun line(context: Context): String? {
        val current = report(context) ?: return null
        return if (current.total <= 0) null else current.line
    }

    /**
     * الزرع التلقائي: بيتنفذ مرة واحدة بس لما حساب واحد على الأقل ينجح.
     * لو كلهم فشلوا (مثلاً الشبكة لسه مقفولة) الفلاج ما بيتكتبش، فبيتعاد في الفتح الجاي.
     */
    suspend fun runIfNeeded(context: Context): Report? {
        if (prefs(context).getBoolean(KEY_DONE, false)) return report(context)
        return seed(context)
    }

    /** نفس الدالة بالاسم ده للتوضيح. */
    suspend fun seedIfNeeded(context: Context): Report? = runIfNeeded(context)

    /** الزرع اليدوي من زرار «ارزع الحسابات المبدئية» — يشتغل في أي وقت ويحدّث التقرير. */
    suspend fun seedNow(context: Context): Report? = seed(context)

    private suspend fun seed(context: Context): Report? {
        synchronized(lock) {
            if (running) return report(context)
            running = true
        }
        try {
            val seeds = readSeed(context)
            if (seeds.isEmpty()) {
                Log.w(TAG, "مفيش حسابات مقروءة في $ASSET")
                return null
            }
            val outcomes = ArrayList<AccountOutcome>(seeds.size)
            var attempted = 0
            for (seed in seeds) {
                val label = labelOf(seed.host)
                val existing = findExisting(context, seed.host, seed.user)
                if (existing != null && existing.total > 0) {
                    outcomes.add(
                        AccountOutcome(
                            name = seed.name,
                            host = seed.host,
                            working = true,
                            existing = true,
                            channels = existing.total,
                            reason = null,
                        ),
                    )
                    continue
                }
                attempted += 1
                val (ok, host) = probe(seed)
                if (ok == null) {
                    outcomes.add(
                        AccountOutcome(
                            name = seed.name,
                            host = seed.host,
                            working = false,
                            existing = false,
                            channels = 0,
                            reason = lastReason,
                        ),
                    )
                    Log.w(TAG, "$label: $lastReason")
                    continue
                }
                // 0.90.24: حساب قديم بدون فهرس (قائمة فاضية) يتشال ويتضاف من جديد بكلمة السر الصح
                val baseAccount = if (existing != null) {
                    runCatching { IptvSources.remove(context, existing.id) }
                    null
                } else {
                    null
                }
                val saved = baseAccount ?: when (
                    val result = IptvSources.addXtreamChecked(
                        context = context,
                        name = seed.name,
                        rawHost = host,
                        user = seed.user,
                        password = seed.password,
                    )
                ) {
                    is IptvSources.SaveResult.Ok -> result.source
                    is IptvSources.SaveResult.Failed -> {
                        outcomes.add(
                            AccountOutcome(
                                name = seed.name,
                                host = host,
                                working = false,
                                existing = false,
                                channels = 0,
                                reason = result.reason,
                            ),
                        )
                        Log.w(TAG, "$label: ${result.reason}")
                        continue
                    }
                }
                val source = saved
                if (source == null) {
                    outcomes.add(
                        AccountOutcome(
                            name = seed.name,
                            host = host,
                            working = false,
                            existing = false,
                            channels = 0,
                            reason = "مقدرتش أحفظ الحساب على الجهاز",
                        ),
                    )
                    continue
                }
                val indexed = XtreamSource.index(
                    context = context,
                    sourceId = source.id,
                    rawHost = host,
                    user = seed.user,
                    password = seed.password,
                ) { _, _ -> }
                when (indexed) {
                    is XtreamSource.Result.Ok -> {
                        outcomes.add(
                            AccountOutcome(
                                name = seed.name,
                                host = host,
                                working = true,
                                existing = false,
                                channels = indexed.total,
                                reason = null,
                            ),
                        )
                    }

                    is XtreamSource.Result.Error -> {
                        IptvSources.remove(context, source.id)
                        outcomes.add(
                            AccountOutcome(
                                name = seed.name,
                                host = host,
                                working = false,
                                existing = false,
                                channels = 0,
                                reason = indexed.message,
                            ),
                        )
                        Log.w(TAG, "$label: ${indexed.message}")
                    }
                }
            }
            val result = Report(
                total = seeds.size,
                attempted = attempted,
                ok = outcomes.count { it.working },
                failed = outcomes.count { !it.working },
                atMs = System.currentTimeMillis(),
                outcomes = outcomes,
            )
            save(context, result)
            Log.i(TAG, "الزرع: ${result.line}")
            return result
        } finally {
            running = false
        }
    }

    /** سبب آخر فشل — بيتقرا مباشرة بعد [probe] عشان يتكتب في التقرير. */
    private var lastReason: String = "السيرفر مش رد"

    private suspend fun probe(seed: Seed): Pair<XtreamTest.Ok?, String> {
        var reason = "السيرفر مش رد — جرّب تاني"
        for (host in hostVariants(seed.host)) {
            when (val test = XtreamProbe.test(host, seed.user, seed.password)) {
                is XtreamTest.Ok -> return test to host
                is XtreamTest.Error -> reason = test.message
            }
        }
        lastReason = reason
        return null to seed.host
    }

    /**
     * شكلين للسيرفر: http و https، ومن غير `/player_api.php` أو أي ?query في الآخر
     * (الـprobe هو اللي بيضيف `/player_api.php`).
     */
    private fun hostVariants(raw: String): List<String> {
        var base = raw.trim().substringBefore('?').substringBefore('#')
        if (base.isEmpty()) return emptyList()
        val apiIndex = base.lowercase(Locale.ROOT).indexOf("/player_api.php")
        if (apiIndex >= 0) base = base.substring(0, apiIndex)
        while (base.endsWith("/")) base = base.dropLast(1)
        if (base.isEmpty()) return emptyList()
        val out = LinkedHashSet<String>()
        val schemeEnd = base.indexOf("://")
        if (schemeEnd >= 0) {
            val scheme = base.substring(0, schemeEnd).lowercase(Locale.ROOT)
            val rest = base.substring(schemeEnd + 3)
            out.add("$scheme://$rest")
            out.add(if (scheme == "https") "http://$rest" else "https://$rest")
        } else {
            out.add("http://$base")
            out.add("https://$base")
        }
        return out.toList()
    }

    private fun save(context: Context, report: Report) {
        val array = JSONArray()
        report.outcomes.forEach { outcome ->
            array.put(
                JSONObject()
                    .put("name", outcome.name)
                    .put("host", outcome.host)
                    .put("ok", outcome.working)
                    .put("existing", outcome.existing)
                    .put("channels", outcome.channels)
                    .put("reason", outcome.reason ?: ""),
            )
        }
        val edit = prefs(context).edit()
            .putInt(KEY_TOTAL, report.total)
            .putInt(KEY_ATTEMPTED, report.attempted)
            .putInt(KEY_OK, report.ok)
            .putInt(KEY_FAILED, report.failed)
            .putLong(KEY_AT, report.atMs)
            .putString(KEY_RESULTS, array.toString())
        // الفلاج بس لما فيه حساب شغال — غير كده يتعاد الزرع في كل فتح.
        if (report.ok > 0) edit.putBoolean(KEY_DONE, true)
        edit.apply()
    }

    private fun readSeed(context: Context): List<Seed> = runCatching {
        val text = context.assets.open(ASSET).bufferedReader(Charsets.UTF_8).use { it.readText() }
        val array = JSONArray(text)
        val out = ArrayList<Seed>(array.length())
        for (index in 0 until array.length()) {
            val item = array.optJSONObject(index) ?: continue
            val host = item.optString("host").trim()
            val user = item.optString("username").trim()
            val password = item.optString("password")
            if (host.isEmpty() || user.isEmpty() || password.isBlank()) continue
            out.add(
                Seed(
                    name = item.optString("name").trim().ifBlank { labelOf(host) },
                    host = host,
                    user = user,
                    password = password,
                ),
            )
        }
        out
    }.getOrElse {
        Log.w(TAG, "مقدرتش أقرا $ASSET")
        emptyList()
    }

    private fun findExisting(context: Context, host: String, user: String): IptvSource? {
        val wanted = hostVariants(host).map { XtreamSource.normalizeHost(it) }.toSet()
        return IptvSources.list(context).firstOrNull { source ->
            source.kind == IptvKind.XTREAM &&
                XtreamSource.normalizeHost(source.endpoint) in wanted &&
                source.user.orEmpty().trim() == user
        }
    }

    private fun labelOf(host: String): String =
        host.substringAfter("://").substringBefore('/').ifBlank { "سيرفر" }
}
