package com.saqoula.tv.data

import android.content.Context
import android.net.Uri
import android.provider.OpenableColumns
import java.io.ByteArrayOutputStream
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
 * الصيغة الحقيقية اللي في ملفات المزوّدين:
 *   host
 *   http://host/player_api.php
 *   username
 *   password
 *   -----&&&-------        ← فاصل بين الحسابات
 *
 * اللي بنتسامح فيه: سطور فاضية، سطور فواصل (فيها && أو كلها شرطات/نجوم)، الـhost من
 * غير بروتوكول، سطر api كامل بعد الـhost، ? زايدة في آخر الـapi، وشرطة/بورت في
 * الـhost. ترتيب السطرين الأخيرين ثابت: اسم المستخدم وبعده كلمة السر.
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
        val blocks = ArrayList<MutableList<String>>()
        var current = ArrayList<String>()
        text.lineSequence().forEach { raw ->
            val line = raw.trim()
            if (line.isEmpty()) return@forEach
            if (isSeparator(line)) {
                if (current.isNotEmpty()) {
                    blocks.add(current)
                    current = ArrayList()
                }
                return@forEach
            }
            if (line.startsWith("#") || line.startsWith("//")) return@forEach
            current.add(line)
        }
        if (current.isNotEmpty()) blocks.add(current)
        val out = ArrayList<XtreamCandidate>()
        blocks.forEach { block ->
            candidateOf(block)?.let { candidate ->
                if (out.none { it.host == candidate.host && it.user == candidate.user }) {
                    out.add(candidate)
                }
            }
        }
        return out
    }

    fun candidateOf(lines: List<String>): XtreamCandidate? {
        if (lines.isEmpty()) return null
        var host = ""
        var hostTaken = false
        val rest = ArrayList<String>()
        for (line in lines) {
            if (line.contains("player_api.php", ignoreCase = true)) {
                if (host.isBlank()) host = hostFromApi(line)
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
        if (host.isBlank() || rest.size < 2) return null
        val user = rest[0].trim()
        val pass = rest[1].trim()
        if (user.isEmpty() || pass.isEmpty()) return null
        return XtreamCandidate(XtreamSource.normalizeHost(host), user, pass)
    }

    /**
     * بيختبر كل حساب ويبني فهرسه، ويضيف الشغال بس. اللي فشل بيتشال من السجل
     * وبيرجع في [IptvImportOutcome.failed] بسبب عربي واضح.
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

    private fun hostFromApi(line: String): String {
        val index = line.indexOf("player_api.php", ignoreCase = true)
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
