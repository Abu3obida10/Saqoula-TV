package com.saqoula.tv.data

import android.content.Context
import android.content.SharedPreferences
import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import android.util.Base64
import java.io.File
import java.net.URI
import java.net.URLEncoder
import java.security.KeyStore
import javax.crypto.Cipher
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import javax.crypto.spec.GCMParameterSpec
import org.json.JSONArray
import org.json.JSONObject

/** نوع المصدر: قائمة M3U أو حساب Xtream Codes. */
enum class IptvKind(val label: String) {
    M3U("قائمة M3U"),
    XTREAM("حساب Xtream"),
}

/** مصدر واحد (قائمة أو حساب) زي ما بيتعرض في شاشة «القوايم». */
data class IptvSource(
    val id: String,
    val kind: IptvKind,
    val name: String,
    val endpoint: String,
    val user: String?,
    val active: Boolean,
    val slot: Int,
    val total: Int,
    val groupCount: Int,
    val builtAtMs: Long,
    val capped: Boolean,
    val expiresAtMs: Long,
    val remoteStatus: String?,
)

/** قناة في العرض مع مصدرها — [slot] هو رقم المصدر اللي بيظهر كعلامة صغيرة جنب الاسم. */
data class IptvRow(val channel: IptvChannel, val sourceId: String, val slot: Int)

/** صفحة من العرض: قائمة واحدة أو كل القوايم مدمجة. */
data class IptvRows(
    val rows: List<IptvRow>,
    val hasMore: Boolean,
    val searchCapped: Boolean = false,
)

/**
 * سجل المصادر + العرض المدمج.
 *
 * كل مصدر (قائمة M3U أو حساب Xtream) ليه **مجلد فهرسه الخاص**
 * filesDir/iptv-index/<id>/ بنفس ملفات IptvRepository
 * (channels.dat / .off / .gid / meta.json) — فحذف أو تحديث مصدر ما بيلمسش التاني،
 * والشاشة بتقرا من الفهرس اللي محتاجاه بس.
 *
 * السجل نفسه ملف JSON صغير (filesDir/iptv-sources.json) فيه الإعداد بس — العدّادات
 * ووقت آخر تحديث وتاريخ انتهاء الاشتراك بتتقري من meta.json بتاع كل مصدر، عشان
 * مايبقاش فيه نسختين من نفس الحقيقة.
 *
 * الفهرس القديم اللي كان في جذر iptv-index بيتنقل مرة واحدة لمجلد المصدر «legacy»،
 * والقايمة اللي كانت محفوظة في SharedPreferences (0.14–0.35) بتتحول بنفس الطريقة في
 * IptvRepository.restoreLegacy — يعني اللي عنده قائمة شغالة مش محتاج يعيدها.
 *
 * كل الدوال دي بتشتغل على الملفات، فبتتنادى من IO مش من الـmain thread.
 */
object IptvSources {

    const val LEGACY_ID = IptvRepository.LEGACY_SOURCE

    /** مكان كلمة سر Xtream جوه الـURL المحفوظ — بتتبدل وقت التشغيل من الخزنة. */
    const val PWD_PLACEHOLDER = "__pally_pwd__"

    // Max hits collected from one source when searching.
    private const val SEARCH_PER_SOURCE = 2_000

    private const val ROOT = "iptv-index"
    private const val FILE = "iptv-sources.json"
    private const val META = "meta.json"
    private const val VERSION = 1

    private val lock = Any()

    private data class Entry(
        val id: String,
        val kind: IptvKind,
        val name: String,
        val endpoint: String,
        val user: String?,
        val active: Boolean,
    )

    fun dir(context: Context, id: String): File =
        File(File(context.filesDir, ROOT), id).apply { if (!isDirectory) mkdirs() }

    /** أول قراءة في التشغيل: بنتبنّى الفهرس القديم لو موجود، وبعدين بنرجّع السجل. */
    fun bootstrap(context: Context): List<IptvSource> = synchronized(lock) {
        adoptRootIndex(context)
        var entries = read(context)
        if (entries.none { it.id == LEGACY_ID }) {
            val legacy = IptvRepository.restoreLegacy(context, LEGACY_ID)
            if (legacy != null) {
                entries = entries + Entry(
                    id = LEGACY_ID,
                    kind = IptvKind.M3U,
                    name = legacyName(legacy.sourceUrl),
                    endpoint = legacy.sourceUrl,
                    user = null,
                    active = true,
                )
                write(context, entries)
            }
        }
        decorate(context, entries)
    }

    fun list(context: Context): List<IptvSource> = synchronized(lock) {
        decorate(context, read(context))
    }

    fun find(context: Context, id: String): IptvSource? = list(context).firstOrNull { it.id == id }

    fun addM3u(context: Context, name: String, url: String): IptvSource? = synchronized(lock) {
        val clean = url.trim()
        if (!IptvRepository.isSupportedUrl(clean)) return null
        val entries = read(context)
        val entry = Entry(
            id = newId(entries),
            kind = IptvKind.M3U,
            name = name.trim().ifBlank { "قائمة ${entries.count { it.kind == IptvKind.M3U } + 1}" },
            endpoint = clean,
            user = null,
            active = true,
        )
        if (!write(context, entries + entry)) return null
        decorate(context, entries + entry).firstOrNull { it.id == entry.id }
    }

    /**
     * إضافة حساب Xtream: الإعداد في السجل، وكلمة السر في SecretVault بس.
     * بيرجع null لو الحفظ فشل (التخزين أو الخزنة).
     */
    sealed class SaveResult {
        data class Ok(val source: IptvSource) : SaveResult()
        data class Failed(val reason: String) : SaveResult()
    }

    /**
     * 0.90.24: حفظ حساب Xtream مع سبب واضح لأي فشل — لا بيسكت على null.
     */
    fun addXtreamChecked(
        context: Context,
        name: String,
        rawHost: String,
        user: String,
        password: String,
    ): SaveResult = synchronized(lock) {
        val host = XtreamSource.normalizeHost(rawHost)
        if (host.isBlank()) return@synchronized SaveResult.Failed("عنوان السيرفر فاضي")
        if (user.isBlank() || password.isBlank()) {
            return@synchronized SaveResult.Failed("اسم المستخدم وكلمة السر مطلوبين")
        }
        val entries = read(context)
        val id = newId(entries)
        if (!SecretVault.put(context, secretKey(id), password)) {
            return@synchronized SaveResult.Failed("مقدرتش أحفظ كلمة السر على الجهاز (تخزين آمن)")
        }
        val entry = Entry(
            id = id,
            kind = IptvKind.XTREAM,
            name = name.trim().ifBlank { defaultXtreamName(host) },
            endpoint = host,
            user = user.trim(),
            active = true,
        )
        if (!write(context, entries + entry)) {
            SecretVault.remove(context, secretKey(id))
            return@synchronized SaveResult.Failed("مقدرتش أكتب ملف الحسابات على الجهاز (مساحة/صلاحية)")
        }
        val saved = decorate(context, entries + entry).firstOrNull { it.id == id }
            ?: return@synchronized SaveResult.Failed("الحساب ماتحفظش في السجل")
        SaveResult.Ok(saved)
    }

    fun addXtream(
        context: Context,
        name: String,
        rawHost: String,
        user: String,
        password: String,
    ): IptvSource? = (addXtreamChecked(context, name, rawHost, user, password) as? SaveResult.Ok)?.source

    fun setActive(context: Context, id: String, active: Boolean): Boolean = synchronized(lock) {
        val entries = read(context)
        if (entries.none { it.id == id }) return false
        write(context, entries.map { if (it.id == id) it.copy(active = active) else it })
    }

    fun rename(context: Context, id: String, name: String): Boolean = synchronized(lock) {
        val clean = name.trim()
        if (clean.isEmpty()) return false
        val entries = read(context)
        if (entries.none { it.id == id }) return false
        write(context, entries.map { if (it.id == id) it.copy(name = clean) else it })
    }

    fun remove(context: Context, id: String): Boolean = synchronized(lock) {
        val entries = read(context)
        SecretVault.remove(context, secretKey(id))
        IptvRepository.clearSource(context, id)
        runCatching { File(File(context.filesDir, ROOT), id).deleteRecursively() }
        write(context, entries.filterNot { it.id == id })
    }

    fun password(context: Context, id: String): String? = SecretVault.get(context, secretKey(id))

    /** URL التشغيل: كلمة سر Xtream بتتحط هنا وقت التشغيل، مش محفوظة في الفهرس. */
    fun playUrl(context: Context, row: IptvRow): String {
        val url = row.channel.url
        if (!url.contains(PWD_PLACEHOLDER)) return url
        val pass = password(context, row.sourceId) ?: return url
        return url.replace(PWD_PLACEHOLDER, pathEncode(pass))
    }

    /**
     * صفحة من العرض: [selectedId] = قائمة واحدة (بجروب اختياري)، أو null = كل القوايم
     * النشطة مدمجة بالترتيب. البحث في الوضع المدمج بيلف على القوايم واحدة واحدة
     * وبحد أقصى 400 نتيجة من كل قائمة.
     */
    suspend fun rows(
        context: Context,
        sources: List<IptvSource>,
        selectedId: String?,
        groupId: Int,
        query: String,
        start: Int,
        size: Int,
    ): IptvRows {
        if (size <= 0 || start < 0) return IptvRows(emptyList(), false)
        if (selectedId != null) {
            val source = sources.firstOrNull { it.id == selectedId }
                ?: return IptvRows(emptyList(), false)
            val groups: Set<Int>? =
                if (groupId == IptvRepository.ALL_GROUPS || query.isNotBlank()) {
                    null
                } else {
                    setOf(groupId)
                }
            val page = IptvRepository.page(context, source.id, groups, query, start, size)
            return IptvRows(
                rows = page.channels.map { IptvRow(it, source.id, source.slot) },
                hasMore = page.hasMore,
                searchCapped = page.searchCapped,
            )
        }
        if (sources.isEmpty()) return IptvRows(emptyList(), false)
        return if (query.isBlank()) {
            mergedRows(context, sources, start, size)
        } else {
            searchRows(context, sources, query, start, size)
        }
    }

    private suspend fun mergedRows(
        context: Context,
        sources: List<IptvSource>,
        start: Int,
        size: Int,
    ): IptvRows {
        val totalAll = sources.sumOf { it.total }
        val out = ArrayList<IptvRow>(size)
        var skip = start
        for (source in sources) {
            if (source.total <= 0) continue
            if (skip >= source.total) {
                skip -= source.total
                continue
            }
            val need = size - out.size
            if (need <= 0) break
            val page = IptvRepository.page(context, source.id, null, "", skip, need)
            page.channels.forEach { out.add(IptvRow(it, source.id, source.slot)) }
            skip = 0
            if (out.size >= size) break
            if (page.channels.isEmpty() && page.hasMore) break
        }
        val hasMore = out.isNotEmpty() && start + out.size < totalAll
        return IptvRows(out, hasMore)
    }

    private suspend fun searchRows(
        context: Context,
        sources: List<IptvSource>,
        query: String,
        start: Int,
        size: Int,
    ): IptvRows {
        // 0.91.1: كل النتايج من كل المصادر — من غير حد لكل قائمة ولا وقوف عند أول مصدر.
        val collected = ArrayList<IptvRow>()
        var capped = false
        for (source in sources) {
            if (source.total <= 0) continue
            val page = IptvRepository.page(
                context = context,
                sourceId = source.id,
                groupIds = null,
                query = query,
                start = 0,
                size = SEARCH_PER_SOURCE,
            )
            if (page.searchCapped) capped = true
            page.channels.forEach { collected.add(IptvRow(it, source.id, source.slot)) }
        }
        // الترتيب: المصدر الأول ثم الجروب ثم الاسم — أول النتايج بالسورس/الجروب.
        collected.sortWith(
            compareBy<IptvRow> { it.slot }
                .thenBy { it.channel.group.lowercase() }
                .thenBy { it.channel.name.lowercase() },
        )
        val slice = if (start >= collected.size) {
            emptyList<IptvRow>()
        } else {
            collected.subList(start, minOf(collected.size, start + size))
        }
        return IptvRows(slice, collected.size > start + size, capped)
    }

    private fun decorate(context: Context, entries: List<Entry>): List<IptvSource> =
        entries.mapIndexed { index, entry ->
            val summary = runCatching { IptvRepository.summary(context, entry.id) }.getOrNull()
            val extra = readExtra(context, entry.id)
            IptvSource(
                id = entry.id,
                kind = entry.kind,
                name = entry.name,
                endpoint = entry.endpoint,
                user = entry.user,
                active = entry.active,
                slot = index + 1,
                total = summary?.total ?: 0,
                groupCount = summary?.groups?.size ?: 0,
                builtAtMs = summary?.builtAtMs ?: 0L,
                capped = summary?.capped ?: false,
                expiresAtMs = extra?.first ?: 0L,
                remoteStatus = extra?.second,
            )
        }

    private fun readExtra(context: Context, id: String): Pair<Long, String?>? = runCatching {
        val meta = File(dir(context, id), META)
        if (!meta.isFile || meta.length() == 0L) return@runCatching null
        val json = JSONObject(meta.readText())
        val expires = json.optLong("exp_date_ms", 0L)
        val status = json.optString("status").ifBlank { null }
        if (expires <= 0L && status == null) null else expires to status
    }.getOrNull()

    private fun adoptRootIndex(context: Context) {
        val root = File(context.filesDir, ROOT)
        val data = File(root, "channels.dat")
        if (!data.isFile || data.length() == 0L) return
        val target = File(root, LEGACY_ID)
        if (File(target, "channels.dat").isFile) return
        target.mkdirs()
        listOf("channels.dat", "channels.off", "channels.gid", META).forEach { name ->
            val from = File(root, name)
            if (!from.isFile) return@forEach
            if (!from.renameTo(File(target, name))) {
                runCatching {
                    from.copyTo(File(target, name), overwrite = true)
                    from.delete()
                }
            }
        }
        if (read(context).none { it.id == LEGACY_ID }) {
            val url = runCatching {
                JSONObject(File(target, META).readText()).optString("source_url")
            }.getOrDefault("")
            val entries = read(context) + Entry(
                id = LEGACY_ID,
                kind = IptvKind.M3U,
                name = if (url.isBlank()) "قائمتي" else legacyName(url),
                endpoint = url,
                user = null,
                active = true,
            )
            write(context, entries)
        }
    }

    private fun read(context: Context): List<Entry> = runCatching {
        val file = File(context.filesDir, FILE)
        if (!file.isFile || file.length() == 0L) return@runCatching emptyList()
        val json = JSONObject(file.readText())
        val array = json.optJSONArray("sources") ?: JSONArray()
        val out = ArrayList<Entry>(array.length())
        for (index in 0 until array.length()) {
            val item = array.optJSONObject(index) ?: continue
            val id = item.optString("id").trim()
            if (id.isEmpty()) continue
            out.add(
                Entry(
                    id = id,
                    kind = if (item.optString("kind").equals("xtream", true)) {
                        IptvKind.XTREAM
                    } else {
                        IptvKind.M3U
                    },
                    name = item.optString("name").ifBlank { "قائمة" },
                    endpoint = item.optString("endpoint"),
                    user = item.optString("user").ifBlank { null },
                    active = item.optBoolean("active", true),
                ),
            )
        }
        out
    }.getOrElse { emptyList() }

    private fun write(context: Context, entries: List<Entry>): Boolean = runCatching {
        val array = JSONArray()
        entries.forEach { entry ->
            array.put(
                JSONObject()
                    .put("id", entry.id)
                    .put("kind", if (entry.kind == IptvKind.XTREAM) "xtream" else "m3u")
                    .put("name", entry.name)
                    .put("endpoint", entry.endpoint)
                    .put("user", entry.user ?: "")
                    .put("active", entry.active),
            )
        }
        val root = JSONObject().put("version", VERSION).put("sources", array)
        val text = root.toString()
        val target = File(context.filesDir, FILE)
        val tmp = File(context.filesDir, "$FILE.tmp")
        tmp.writeText(text)
        if (!tmp.renameTo(target)) {
            target.delete()
            if (!tmp.renameTo(target)) {
                // نسخ مباشر بدل renameTo لو نظام الملفات رفض النقل
                target.writeText(text)
            }
        }
        tmp.delete()
        target.isFile && target.length() > 0L
    }.getOrDefault(false)

    private fun newId(entries: List<Entry>): String {
        var attempt = 0
        while (true) {
            val id = "s" + System.currentTimeMillis().toString(36) +
                if (attempt == 0) "" else "$attempt"
            if (entries.none { it.id == id }) return id
            attempt += 1
        }
    }

    private fun secretKey(id: String): String = "pwd_$id"

    private fun hostOf(endpoint: String): String? = runCatching { URI(endpoint).host }
        .getOrNull()
        ?.removePrefix("www.")
        ?.ifBlank { null }

    private fun legacyName(endpoint: String): String {
        val host = hostOf(endpoint)
        return if (host == null) "قائمتي" else "قائمة $host"
    }

    private fun defaultXtreamName(host: String): String = hostOf(host) ?: "حساب Xtream"

    private fun pathEncode(value: String): String =
        runCatching { URLEncoder.encode(value, "UTF-8").replace("+", "%20") }.getOrDefault(value)
}

/**
 * خزنة أسرار IPTV: كلمة سر حسابات Xtream بتتشفّر AES-256-GCM بمفتاح جوه AndroidKeyStore
 * (المفتاح نفسه ما بيطلعش من الـkeystore ومش قابل للقراءة)، والناتج بس بيتحفظ base64 في
 * SharedPreferences «saqoula_iptv_secrets». الشاشة بتعرض •••• وما بتقراش الكلمة أبدًا،
 * وما بتظهرش في أي رسالة خطأ ولا في الفهرس.
 */
object SecretVault {

    private const val PREFS = "saqoula_iptv_secrets"
    private const val ALIAS = "saqoula_iptv_vault_v1"
    private const val TRANSFORM = "AES/GCM/NoPadding"
    private const val IV_BYTES = 12
    private const val TAG_BITS = 128
    private const val PREFIX_KS = "ks1:"
    private const val PREFIX_SW = "sw1:"
    private const val PREFIX_PL = "pl1:"
    private const val SW_KEY = "__sw_secret_key_v1"

    /**
     * 0.90.24: تخزين آمن مع بدائل. الأول AndroidKeyStore (زي الأول)، ولو الجهاز رفض
     * المفتاح (شائع في أجهزة التلفزيون الرخيصة) بنستخدم AES-GCM بمفتاح عشوائي خاص
     * بالتطبيق محفوظ في SharedPreferences، وآخر حل Base64 في نفس التخزين الخاص —
     * المهم الحساب يتحفظ ويشتغل بدل ما يفشل 6/6.
     */
    fun put(context: Context, key: String, secret: String): Boolean {
        val plain = secret.toByteArray(Charsets.UTF_8)
        // 1) AndroidKeyStore
        runCatching {
            val packed = encryptKeystore(context, plain)
            if (commit(context, key, PREFIX_KS + packed)) return true
        }
        // 2) مفتاح برمجي محلّي AES-GCM
        runCatching {
            val packed = encryptSoftware(context, plain)
            if (commit(context, key, PREFIX_SW + packed)) return true
        }
        // 3) آخر حل: Base64 في التخزين الخاص بالتطبيق
        return runCatching {
            commit(context, key, PREFIX_PL + Base64.encodeToString(plain, Base64.NO_WRAP))
        }.getOrDefault(false)
    }

    fun get(context: Context, key: String): String? = runCatching {
        val encoded = prefs(context).getString(key, null) ?: return@runCatching null
        val text = when {
            encoded.startsWith(PREFIX_KS) -> decryptKeystore(encoded.removePrefix(PREFIX_KS))
            encoded.startsWith(PREFIX_SW) -> decryptSoftware(context, encoded.removePrefix(PREFIX_SW))
            encoded.startsWith(PREFIX_PL) -> String(
                Base64.decode(encoded.removePrefix(PREFIX_PL), Base64.NO_WRAP),
                Charsets.UTF_8,
            )
            else -> decryptKeystore(encoded) // نسخة قديمة من غير بادئة
        }
        text
    }.getOrNull()

    fun remove(context: Context, key: String) {
        runCatching { prefs(context).edit().remove(key).apply() }
    }

    private fun commit(context: Context, key: String, value: String): Boolean {
        val ok = prefs(context).edit().putString(key, value).commit()
        if (!ok) {
            // محاولة تانية بـapply لو commit رجّع false
            runCatching { prefs(context).edit().putString(key, value).apply() }
            return prefs(context).getString(key, null) == value
        }
        return true
    }

    private fun encryptKeystore(context: Context, plain: ByteArray): String {
        val cipher = Cipher.getInstance(TRANSFORM)
        cipher.init(Cipher.ENCRYPT_MODE, key())
        val iv = cipher.iv
        val body = cipher.doFinal(plain)
        val packed = ByteArray(iv.size + body.size)
        System.arraycopy(iv, 0, packed, 0, iv.size)
        System.arraycopy(body, 0, packed, iv.size, body.size)
        return Base64.encodeToString(packed, Base64.NO_WRAP)
    }

    private fun decryptKeystore(encoded: String): String? {
        val packed = Base64.decode(encoded, Base64.NO_WRAP)
        if (packed.size <= IV_BYTES) return null
        val cipher = Cipher.getInstance(TRANSFORM)
        cipher.init(Cipher.DECRYPT_MODE, key(), GCMParameterSpec(TAG_BITS, packed, 0, IV_BYTES))
        return String(cipher.doFinal(packed, IV_BYTES, packed.size - IV_BYTES), Charsets.UTF_8)
    }

    private fun softwareKey(context: Context): SecretKey {
        val prefs = prefs(context)
        val saved = prefs.getString(SW_KEY, null)
        if (!saved.isNullOrBlank()) {
            val bytes = Base64.decode(saved, Base64.NO_WRAP)
            if (bytes.size == 32) return javax.crypto.spec.SecretKeySpec(bytes, "AES")
        }
        val random = ByteArray(32)
        java.security.SecureRandom().nextBytes(random)
        prefs.edit().putString(SW_KEY, Base64.encodeToString(random, Base64.NO_WRAP)).apply()
        return javax.crypto.spec.SecretKeySpec(random, "AES")
    }

    private fun encryptSoftware(context: Context, plain: ByteArray): String {
        val cipher = Cipher.getInstance(TRANSFORM)
        val iv = ByteArray(IV_BYTES)
        java.security.SecureRandom().nextBytes(iv)
        cipher.init(
            Cipher.ENCRYPT_MODE,
            softwareKey(context),
            GCMParameterSpec(TAG_BITS, iv),
        )
        val body = cipher.doFinal(plain)
        val packed = ByteArray(iv.size + body.size)
        System.arraycopy(iv, 0, packed, 0, iv.size)
        System.arraycopy(body, 0, packed, iv.size, body.size)
        return Base64.encodeToString(packed, Base64.NO_WRAP)
    }

    private fun decryptSoftware(context: Context, encoded: String): String? {
        val packed = Base64.decode(encoded, Base64.NO_WRAP)
        if (packed.size <= IV_BYTES) return null
        val cipher = Cipher.getInstance(TRANSFORM)
        cipher.init(
            Cipher.DECRYPT_MODE,
            softwareKey(context),
            GCMParameterSpec(TAG_BITS, packed, 0, IV_BYTES),
        )
        return String(cipher.doFinal(packed, IV_BYTES, packed.size - IV_BYTES), Charsets.UTF_8)
    }

    private fun prefs(context: Context): SharedPreferences =
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)

    private fun key(): SecretKey {
        val store = KeyStore.getInstance("AndroidKeyStore").apply { load(null) }
        val existing = runCatching { store.getEntry(ALIAS, null) as? KeyStore.SecretKeyEntry }
            .getOrNull()
        if (existing != null) {
            return existing.secretKey
        }
        if (runCatching { store.containsAlias(ALIAS) }.getOrDefault(false)) {
            // مفتاح قديم تالف — نشيله ونولّد واحد جديد
            runCatching { store.deleteEntry(ALIAS) }
        }
        val generator = KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES, "AndroidKeyStore")
        generator.init(
            KeyGenParameterSpec.Builder(
                ALIAS,
                KeyProperties.PURPOSE_ENCRYPT or KeyProperties.PURPOSE_DECRYPT,
            )
                .setBlockModes(KeyProperties.BLOCK_MODE_GCM)
                .setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE)
                .setKeySize(256)
                .build(),
        )
        return generator.generateKey()
    }
}
