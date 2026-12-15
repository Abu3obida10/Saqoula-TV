package com.saqoula.tv.data

import android.content.Context
import android.util.Log
import org.json.JSONArray

/**
 * زرع حسابات Xtream المبدئية (0.68.0).
 *
 * `assets/xtream_seed.json` فيه array من `{name, host, username, password}`.
 * بيتقرا **على أول تشغيل بس** (المفتاح `xtream_seed_v1` في SharedPreferences)، وكل حساب:
 * اختبار اتصال بـ[XtreamProbe]، ولو شغال بيتحفظ بالطريقة العادية ([IptvSources.addXtream]
 * — كلمة السر AES-GCM في [SecretVault] + فهرس على القرص بنفس صيغة [IptvRepository])،
 * ولو فشل بيتكتب سببه في اللوج وبنتخطاه والتطبيق بيكمل عادي.
 *
 * الحساب الموجود بالفعل (نفس السيرفر ونفس اسم المستخدم) ما بيتضافش تاني، ولو عنده فهرس
 * بيتعدّ شغال. واللوج مافيهوش أي كلمة سر — السيرفر والسبب بس.
 *
 * الزرع بيبدأ من `MainActivity.onCreate` على coroutine في الخلفية، فمابيمنعش فتح التطبيق،
 * وشاشة «القوايم» بتقرا [line] وتكتب سطره الصغير: «6 حسابات اترست تلقائيًا · N شغال».
 */
object XtreamSeed {

    private const val TAG = "SaqoulaSeed"
    private const val PREFS = "saqoula_iptv_seed"
    private const val KEY_DONE = "xtream_seed_v1"
    private const val KEY_TOTAL = "xtream_seed_v1_total"
    private const val KEY_OK = "xtream_seed_v1_ok"
    private const val KEY_SKIPPED = "xtream_seed_v1_skipped"
    private const val KEY_FAILED = "xtream_seed_v1_failed"
    private const val KEY_LOG = "xtream_seed_v1_log"
    private const val ASSET = "xtream_seed.json"
    private const val MAX_LOG_LINES = 10

    private val lock = Any()

    /** الزرع شغال دلوقتي — الشاشة بتستنى عليه بدل ما تقول مفيش. */
    @Volatile
    var running: Boolean = false
        private set

    /** نتيجة الزرع زي ما اتحفظت على الجهاز. */
    data class Status(
        val total: Int,
        val ok: Int,
        val skipped: Int,
        val failed: Int,
        val log: String?,
    )

    private data class Seed(
        val name: String,
        val host: String,
        val user: String,
        val password: String,
    )

    /** نتيجة الزرع، أو null لو لسه مابدأش / ما اتمش خالص. */
    fun status(context: Context): Status? {
        val prefs = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
        if (!prefs.getBoolean(KEY_DONE, false)) return null
        return Status(
            total = prefs.getInt(KEY_TOTAL, 0),
            ok = prefs.getInt(KEY_OK, 0),
            skipped = prefs.getInt(KEY_SKIPPED, 0),
            failed = prefs.getInt(KEY_FAILED, 0),
            log = prefs.getString(KEY_LOG, null)?.ifBlank { null },
        )
    }

    /** السطر الصغير في شاشة القوايم: «6 حسابات اترست تلقائيًا · 4 شغال». */
    fun line(status: Status?): String? {
        if (status == null || status.total <= 0) return null
        val base = "${status.total} حسابات اترست تلقائيًا · ${status.ok} شغال"
        return if (status.failed > 0) "$base · ${status.failed} فشل" else base
    }

    fun line(context: Context): String? = line(status(context))

    /**
     * الزرع نفسه. بيتنفذ مرة واحدة بس: أول تشغيل، ولو المفتاح موجود بيرجع النتيجة المحفوظة
     * على طول. آمن لو اتنادى مرتين في نفس اللحظة (قفل + [running]).
     */
    suspend fun runIfNeeded(context: Context): Status? {
        val prefs = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
        if (prefs.getBoolean(KEY_DONE, false)) return status(context)
        synchronized(lock) {
            if (running) return status(context)
            running = true
        }
        try {
            val seeds = readSeed(context)
            if (seeds.isEmpty()) {
                Log.w(TAG, "مفيش حسابات مقروءة في $ASSET — الزرع ما اتنفذش")
                return null
            }
            var ok = 0
            var skipped = 0
            val problems = ArrayList<String>()
            for (seed in seeds) {
                val label = labelOf(seed.host)
                val existing = findExisting(context, seed.host, seed.user)
                if (existing != null) {
                    skipped += 1
                    if (existing.total > 0) {
                        ok += 1
                    } else {
                        problems.add("$label — موجود بس بلا فهرس")
                    }
                    continue
                }
                val test = XtreamProbe.test(seed.host, seed.user, seed.password)
                if (test is XtreamTest.Error) {
                    problems.add("$label — ${test.message}")
                    Log.w(TAG, "$label: ${test.message}")
                    continue
                }
                val created = IptvSources.addXtream(
                    context = context,
                    name = seed.name,
                    rawHost = seed.host,
                    user = seed.user,
                    password = seed.password,
                )
                if (created == null) {
                    problems.add("$label — مقدرتش أحفظ الحساب على الجهاز")
                    Log.w(TAG, "$label: الحفظ فشل")
                    continue
                }
                val indexed = XtreamSource.index(
                    context = context,
                    sourceId = created.id,
                    rawHost = seed.host,
                    user = seed.user,
                    password = seed.password,
                ) { _, _ -> }
                when (indexed) {
                    is XtreamSource.Result.Ok -> ok += 1
                    is XtreamSource.Result.Error -> {
                        IptvSources.remove(context, created.id)
                        problems.add("$label — ${indexed.message}")
                        Log.w(TAG, "$label: ${indexed.message}")
                    }
                }
            }
            val result = Status(
                total = seeds.size,
                ok = ok,
                skipped = skipped,
                failed = seeds.size - ok,
                log = problems.take(MAX_LOG_LINES).joinToString("\n").ifBlank { null },
            )
            prefs.edit()
                .putBoolean(KEY_DONE, true)
                .putInt(KEY_TOTAL, result.total)
                .putInt(KEY_OK, result.ok)
                .putInt(KEY_SKIPPED, result.skipped)
                .putInt(KEY_FAILED, result.failed)
                .putString(KEY_LOG, result.log)
                .apply()
            Log.i(TAG, "الزرع خلص: ${result.ok} شغال من ${result.total}")
            return result
        } finally {
            running = false
        }
    }

    private fun readSeed(context: Context): List<Seed> = runCatching {
        val text = context.assets.open(ASSET).bufferedReader(Charsets.UTF_8).use { it.readText() }
        val array = JSONArray(text)
        val out = ArrayList<Seed>(array.length())
        for (index in 0 until array.length()) {
            val item = array.optJSONObject(index) ?: continue
            val host = XtreamSource.normalizeHost(item.optString("host"))
            val user = item.optString("username").trim()
            val password = item.optString("password")
            if (host.isBlank() || user.isEmpty() || password.isBlank()) continue
            out.add(
                Seed(
                    name = item.optString("name").trim(),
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
        val wanted = XtreamSource.normalizeHost(host)
        return IptvSources.list(context).firstOrNull { source ->
            source.kind == IptvKind.XTREAM &&
                XtreamSource.normalizeHost(source.endpoint) == wanted &&
                source.user.orEmpty().trim() == user
        }
    }

    private fun labelOf(host: String): String =
        host.removePrefix("http://").removePrefix("https://").ifBlank { "سيرفر" }
}
