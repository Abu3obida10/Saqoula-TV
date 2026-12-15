package com.saqoula.tv.data

import android.content.Context
import android.net.Uri
import android.provider.OpenableColumns
import java.io.ByteArrayOutputStream
import java.net.URLDecoder
import java.util.Locale

/** حساب من ملف الاستيراد — من غير أي عرض لكلمة السر في أي مكان. */
data class XtreamCandidate(val host: String, val user: String, val password: String)

data class IptvImportFailure(val label: String, val reason: String)

data class IptvImportOutcome(
    val total: Int,
    val added: List<String>,
    val failed: List<IptvImportFailure>,
)

/**
 * استيراد حسابات Xtream من ملف .txt (أو أكتر) بمحلّل مرن.
 *
 * الصيغ المدعومة — كلها بنفس الاستيراد، والملف ممكن يخلط بينها:
 *
 *  1) البلوك (صيغة مزوّدي الخدمة):
 *       host
 *       host [[personal-link-ebxbtv8bhxyu-QV1P]]
 *       username
 *       password
 *       -----&&&-------        ← فاصل بين الحسابات
 *
 *  2) سطر واحد بصيغة get.php:
 *       http://host:port/get.php?username=X&password=Y&type=m3u_plus&output=ts
 *
 *  3) سطر واحد بصيغة player_api:
 *       http://host:port/player_api.php?username=X&password=Y
 *       أو من غير الهوست:  player_api.php?username=X&password=Y
 *
 *  4) سطر واحد بفواصل (CSV):
 *       host:port,user,pass     أو     http://host:port,user,pass
 *
 *  5) سطر واحد بمسافات: host:port user pass
 *
 * اللي بنتسامح فيه كمان: سطور فاضية، سطور فواصل (فيها && أو كلها شرطات/نجوم)،
 * الـhost من غير بروتوكول، ? زايدة في آخر الـapi، وشرطة/بورت في الـhost.
 *
 * ممنوع أي باسورد يتطبع في اللوج، في الشاشة، أو في رسالة خطأ — التسمية في النتيجة
 * باسم السيرفر ورقم الحساب بس.
 */
object IptvImport {

    private const val MAX_FILE_BYTES = 2 * 1024 * 1024

    fun readText(context: Context, uri: Uri): String? = runCatching {
        context.contentResolver.openInputStream(uri)?.use { stream ->
            val out = ByteArrayOutputStream(1 shl 14)
            val buffer = ByteArray(1 shl 14)
            var total = 0
            while (true) {
                val read = stream.read(buffer)
                if (read <= 0) break
                total += read
                if (total > MAX_FILE_BYTES) return@use null
                out.write(buffer, 0, read)
            }
            String(out.toByteArray(), Charsets.UTF_8).removePrefix("\uFEFF")
        }
    }.getOrNull()

    fun displayName(context: Context, uri: Uri): String {
        val name = runCatching {
            context.contentResolver.query(uri, null, null, null, null)?.use { cursor ->
                if (!cursor.moveToFirst()) return@use null
                val index = cursor.getColumnIndex(OpenableColumns.DISPLAY_NAME)
                if (index < 0) null else cursor.getString(index)
            }
        }.getOrNull()
        return name?.ifBlank { null } ?: (uri.lastPathSegment ?: "ملف")
    }

    /** كل الحسابات اللي في النص، بالترتيب ومن غير تكرار. */
    fun parse(text: String): List<XtreamCandidate> {
        var block = ArrayList<String>()
        val out = ArrayList<XtreamCandidate>()
        val blockParser: (List<String>) -> Unit = { lines ->
            if (lines.isNotEmpty()) candidateOf(lines)?.let { put(out, it) }
        }
        text.lineSequence().forEach { raw ->
            val line = raw.trim()
            if (line.isEmpty()) return@forEach
            if (isSeparator(line)) {
                blockParser(block)
                block = ArrayList()
                return@forEach
            }
            if (line.startsWith("#") || line.startsWith("//")) return@forEach
            val single = singleLine(line)
            if (single != null) {
                blockParser(block)
                block = ArrayList()
                put(out, single)
                return@forEach
            }
            block.add(line)
        }
        blockParser(block)
        return out
    }

    private fun put(into: MutableList<XtreamCandidate>, candidate: XtreamCandidate) {
        if (candidate.host.isBlank() || candidate.user.isBlank() || candidate.password.isBlank()) {
            return
        }
        if (into.none { it.host == candidate.host && it.user == candidate.user }) {
            into.add(candidate)
        }
    }

    /** سطر واحد كامل فيه كل حاجة — لو مش كذلك بيرجع null وبيتعامل كبلوك. */
    private fun singleLine(line: String): XtreamCandidate? {
        val lower = line.lowercase(Locale.ROOT)
        if (lower.contains("get.php") || lower.contains("player_api.php")) {
            val user = queryParam(line, "username")
            val pass = queryParam(line, "password")
            if (!user.isNullOrBlank() && !pass.isNullOrBlank()) {
                val host = hostFromScript(line)
                if (host.isNotBlank()) {
                    return XtreamCandidate(XtreamSource.normalizeHost(host), user, pass)
                }
            }
            return null
        }
        if (line.contains(',')) {
            val parts = line.split(',').map { it.trim() }.filter { it.isNotEmpty() }
            if (parts.size >= 3) {
                val host = parts[0]
                val user = parts[1]
                val pass = parts[2]
                if (looksLikeHost(host) && user.none { it.isWhitespace() } &&
                    pass.none { it.isWhitespace() }
                ) {
                    return XtreamCandidate(XtreamSource.normalizeHost(host), user, pass)
                }
            }
            return null
        }
        val tokens = line.split(' ', '\t', '|', ';').map { it.trim() }.filter { it.isNotEmpty() }
        if (tokens.size == 3 && looksLikeHost(tokens[0])) {
            return XtreamCandidate(
                host = XtreamSource.normalizeHost(tokens[0]),
                user = tokens[1],
                password = tokens[2],
            )
        }
        return null
    }

    fun candidateOf(lines: List<String>): XtreamCandidate? {
        if (lines.isEmpty()) return null
        var host = ""
        var hostTaken = false
        val rest = ArrayList<String>()
        for (line in lines) {
            val lower = line.lowercase(Locale.ROOT)
            if (lower.contains("get.php") || lower.contains("player_api.php")) {
                val user = queryParam(line, "username")
                val pass = queryParam(line, "password")
                if (!user.isNullOrBlank() && !pass.isNullOrBlank()) {
                    val inlineHost = hostFromScript(line)
                    if (inlineHost.isNotBlank()) {
                        return XtreamCandidate(
                            XtreamSource.normalizeHost(inlineHost),
                            user,
                            pass,
                        )
                    }
                }
                if (host.isBlank()) host = hostFromScript(line)
                hostTaken = true
                continue
            }
            if (!hostTaken && rest.isEmpty() && line.none { it.isWhitespace() }) {
                host = hostOnly(line)
                hostTaken = true
                continue
            }
            rest.add(line)
        }
        if (host.isBlank()) return null
        if (rest.size >= 2) {
            val user = rest[0].trim()
            val pass = rest[1].trim()
            if (user.isEmpty() || pass.isEmpty()) return null
            return XtreamCandidate(XtreamSource.normalizeHost(host), user, pass)
        }
        if (rest.size == 1) {
            val pair = rest[0]
            val cut = listOf(pair.indexOf(':'), pair.indexOf('|'), pair.indexOf(';'))
                .filter { it > 0 }
                .minOrNull()
            if (cut != null) {
                val user = pair.substring(0, cut).trim()
                val pass = pair.substring(cut + 1).trim()
                if (user.isNotEmpty() && pass.isNotEmpty()) {
                    return XtreamCandidate(XtreamSource.normalizeHost(host), user, pass)
                }
            }
        }
        return null
    }

    /**
     * **بيختبر كل حساب الأول** وبعدين يحفظ الشغال بس ويبني فهرسه.
     * ده اللي بيمنع إن حساب غلط أو موقوف يتسجل في السجل من غير قنوات (وكان بيفضل
     * ظاهر كأنه مضاف ومفيش وراه حاجة). اللي فشل بيرجع في [IptvImportOutcome.failed]
     * بسبب عربي واضح، ومفيش أي أثر ليه على الجهاز.
     */
    suspend fun import(
        context: Context,
        candidates: List<XtreamCandidate>,
        onProgress: (attempted: Int, total: Int, label: String) -> Unit,
    ): IptvImportOutcome {
        val added = ArrayList<String>()
        val failed = ArrayList<IptvImportFailure>()
        var index = 0
        for (candidate in candidates) {
            index += 1
            val label = labelOf(candidate, index)
            onProgress(index, candidates.size, label)
            val test = XtreamProbe.test(candidate.host, candidate.user, candidate.password)
            if (test is XtreamTest.Error) {
                failed.add(IptvImportFailure(label, test.message))
                continue
            }
            val created = IptvSources.addXtream(
                context = context,
                name = "",
                rawHost = candidate.host,
                user = candidate.user,
                password = candidate.password,
            )
            if (created == null) {
                failed.add(IptvImportFailure(label, "مقدرتش أحفظ الحساب على الجهاز"))
                continue
            }
            val result = XtreamSource.index(
                context = context,
                sourceId = created.id,
                rawHost = candidate.host,
                user = candidate.user,
                password = candidate.password,
            ) { _, _ -> }
            when (result) {
                is XtreamSource.Result.Ok -> {
                    added.add("$label — ${result.total} قناة")
                }

                is XtreamSource.Result.Error -> {
                    IptvSources.remove(context, created.id)
                    failed.add(IptvImportFailure(label, result.message))
                }
            }
        }
        return IptvImportOutcome(candidates.size, added, failed)
    }

    private fun labelOf(candidate: XtreamCandidate, index: Int): String =
        "حساب $index — ${hostLabel(candidate.host)}"

    private fun hostLabel(host: String): String =
        host.removePrefix("http://").removePrefix("https://").ifBlank { "سيرفر" }

    private fun isSeparator(line: String): Boolean {
        if (line.contains("&&")) return true
        val stripped = line.filterNot { char ->
            char == '-' || char == '_' || char == '*' || char == '=' || char == '+' ||
                char == '#' || char == '|' || char == '.' || char.isWhitespace()
        }
        return stripped.isEmpty() && line.length >= 3
    }

    private fun looksLikeHost(value: String): Boolean {
        val text = value.trim()
        if (text.isEmpty() || text.any { it.isWhitespace() }) return false
        return text.contains("://") || text.contains('.') || text.contains(':')
    }

    private fun queryParam(line: String, name: String): String? {
        val query = line.substringAfter('?', "")
        if (query.isEmpty()) return null
        for (part in query.split('&')) {
            val cut = part.indexOf('=')
            if (cut <= 0) continue
            val key = part.substring(0, cut).trim()
            if (!key.equals(name, ignoreCase = true)) continue
            val raw = part.substring(cut + 1).trim()
            val decoded = runCatching { URLDecoder.decode(raw, "UTF-8") }.getOrDefault(raw)
            return decoded.ifBlank { null }
        }
        return null
    }

    private fun hostFromScript(line: String): String {
        val index = listOf(
            line.indexOf("get.php", ignoreCase = true),
            line.indexOf("player_api.php", ignoreCase = true),
        ).filter { it >= 0 }.minOrNull() ?: -1
        val prefix = if (index > 0) line.substring(0, index) else line
        return hostOnly(prefix)
    }

    /** يسيب scheme + host + port بس، ويشيل أي مسار أو ?query أو / في الآخر. */
    private fun hostOnly(raw: String): String {
        var value = raw.trim().trim('\'', '"').trim()
        value = value.substringBefore('?').substringBefore('#')
        val schemeEnd = value.indexOf("://")
        if (schemeEnd >= 0) {
            val scheme = value.substring(0, schemeEnd).lowercase(Locale.ROOT)
            var rest = value.substring(schemeEnd + 3).trim()
            val slash = rest.indexOf('/')
            if (slash >= 0) rest = rest.substring(0, slash)
            return "$scheme://$rest"
        }
        val slash = value.indexOf('/')
        if (slash >= 0) value = value.substring(0, slash)
        return value
    }
}
