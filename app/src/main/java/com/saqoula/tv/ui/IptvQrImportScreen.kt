package com.saqoula.tv.ui

import android.content.Context
import android.graphics.Bitmap
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.tv.material3.Text
import com.google.zxing.BarcodeFormat
import com.google.zxing.qrcode.QRCodeWriter
import com.saqoula.tv.data.IptvBuildResult
import com.saqoula.tv.data.IptvImport
import com.saqoula.tv.data.IptvRepository
import com.saqoula.tv.data.IptvSource
import com.saqoula.tv.data.IptvSources
import com.saqoula.tv.data.XtreamCandidate
import com.saqoula.tv.data.XtreamProbe
import com.saqoula.tv.data.XtreamSource
import com.saqoula.tv.data.XtreamTest
import com.saqoula.tv.ui.theme.CardNavy
import com.saqoula.tv.ui.theme.CardNavyHigh
import com.saqoula.tv.ui.theme.Gold
import com.saqoula.tv.ui.theme.Line
import com.saqoula.tv.ui.theme.Live
import com.saqoula.tv.ui.theme.Muted
import com.saqoula.tv.ui.theme.SoftWhite
import java.io.BufferedInputStream
import java.io.ByteArrayOutputStream
import java.io.InputStream
import java.io.OutputStream
import java.net.Inet4Address
import java.net.InetSocketAddress
import java.net.NetworkInterface
import java.net.ServerSocket
import java.net.Socket
import java.net.URLDecoder
import java.util.Locale
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.atomic.AtomicBoolean
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withContext

/**
 * استيراد من الموبايل بـQR — 0.82.0.
 *
 * الشاشة بتشغّل سيرفر صغير على الجهاز نفسه (منفذ 8787) وبتوري كود QR فيه رابط
 * الصفحة + كود أمان 4 أرقام. الموبايل يفتح الصفحة على نفس الواي فاي، ويرفع ملف
 * (M3U/M3U8/TXT/JSON) أو يلزق رابط قائمة أو يوزر/باس/هوست — والتطبيق يعرف النوع
 * لوحده ويضيفه كقائمة أو كحساب Xtream، ويوري «اتضاف ✓» أو سبب الفشل بالعربي.
 *
 * كل حاجة محلية: مفيش أي اتصال بالإنترنت غير اللي التطبيق بيعمله أصلًا، والسيرفر
 * بيتقفل أول ما تخرج من الشاشة.
 */
@Composable
internal fun IptvQrImportPanel(
    onClose: () -> Unit,
    onImported: () -> Unit,
) {
    val context = LocalContext.current
    val code = remember { ((System.currentTimeMillis() / 1000L) % 9000L + 1000L).toString() }
    val address = remember { localIpv4() }
    val server = remember(code) { IptvQrServer(context.applicationContext, code) }
    var running by remember { mutableStateOf(false) }
    var started by remember { mutableStateOf(false) }
    var message by remember { mutableStateOf<String?>(null) }
    var lines by remember { mutableStateOf<List<String>>(emptyList()) }

    DisposableEffect(server) {
        server.onLine = { line ->
            lines = (listOf(line) + lines).take(5)
            message = line
            if (line.startsWith("✓")) onImported()
        }
        val error = server.start()
        started = true
        running = error == null
        if (error != null) message = error
        onDispose {
            server.onLine = null
            server.stop()
        }
    }

    val payload = if (address == null) null else "http://$address:$IPTV_QR_PORT/?c=$code"
    val bitmap = remember(payload) { payload?.let { qrBitmap(it) } }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(CardNavy, IPTV_PANEL_SHAPE)
            .border(1.dp, Line, IPTV_PANEL_SHAPE)
            .padding(10.dp),
        verticalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        Text(
            text = "استيراد من الموبايل (QR)",
            color = Gold,
            fontSize = 14.sp,
            fontWeight = FontWeight.Bold,
            maxLines = 1,
        )
        AutoSizeText(
            text = "افتح كاميرا الموبايل على الكود — الصفحة بتفتح من التلفزيون نفسه على نفس " +
                "شبكة الواي فاي، وبعد ما ترفع الملف أو تلزق الرابط بتقفل لوحدها لما ترجع",
            color = Muted,
            fontSize = 11.sp,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis,
        )
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(10.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            if (bitmap != null) {
                Image(
                    bitmap = bitmap.asImageBitmap(),
                    contentDescription = "كود QR",
                    modifier = Modifier.size(240.dp),
                )
            } else {
                Spacer(Modifier.size(240.dp))
            }
            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(4.dp),
            ) {
                AutoSizeText(
                    text = if (payload != null) "الرابط: $address:$IPTV_QR_PORT" else "مفيش شبكة",
                    color = SoftWhite,
                    fontSize = 12.sp,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Text(
                    text = "كود الأمان: $code",
                    color = Gold,
                    fontSize = 18.sp,
                    fontWeight = FontWeight.Bold,
                    maxLines = 1,
                )
                AutoSizeText(
                    text = when {
                        address == null -> "وصّل التلفزيون بالواي فاي الأول وبعدين افتح الشاشة تاني"
                        running -> "السيرفر شغال على المنفذ $IPTV_QR_PORT"
                        started -> "السيرفر مش شغال — جرّب تقفل الشاشة وتفتحها"
                        else -> "بيفتح السيرفر…"
                    },
                    color = if (running) SoftWhite else Live,
                    fontSize = 11.sp,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )
                AutoSizeText(
                    text = "الأنواع المفهومة: ملف M3U أو M3U8، ملف .txt بحسابات، أو نص فيه رابط " +
                        "get.php / player_api أو host,user,pass",
                    color = Muted,
                    fontSize = 10.sp,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
        val hint = message
        if (hint != null) {
            AutoSizeText(
                text = hint,
                color = if (hint.startsWith("✓")) Gold else Live,
                fontSize = 12.sp,
                fontWeight = FontWeight.Bold,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
            )
        }
        if (lines.isNotEmpty()) {
            Column(verticalArrangement = Arrangement.spacedBy(1.dp)) {
                lines.forEach { line ->
                    AutoSizeText(
                        text = line,
                        color = if (line.startsWith("✓")) SoftWhite else Muted,
                        fontSize = 10.sp,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }
        }
        Spacer(Modifier.height(2.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            SmallButton(label = "رجوع", onAction = onClose)
        }
    }
}

internal const val IPTV_QR_PORT = 8787

/** أول IPv4 غير loopback على الجهاز (عنوان التلفزيون على الواي فاي). */
private fun localIpv4(): String? = runCatching {
    NetworkInterface.getNetworkInterfaces()?.toList()
        ?.flatMap { pad -> pad.inetAddresses.toList() }
        ?.firstOrNull { address -> !address.isLoopbackAddress && address is Inet4Address }
        ?.hostAddress
}.getOrNull()

/** كود QR كـBitmap من نص، بمكتبة zxing الجوّه التطبيق. */
private fun qrBitmap(text: String): Bitmap? = runCatching {
    val side = 512
    val matrix = QRCodeWriter().encode(text, BarcodeFormat.QR_CODE, side, side)
    val width = matrix.width
    val height = matrix.height
    val pixels = IntArray(width * height)
    for (row in 0 until height) {
        for (column in 0 until width) {
            pixels[row * width + column] =
                if (matrix[column, row]) 0xFF000000.toInt() else 0xFFFFFFFF.toInt()
        }
    }
    Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888).apply {
        setPixels(pixels, 0, width, 0, 0, width, height)
    }
}.getOrNull()

/**
 * سيرفر HTTP صغير جوّه التطبيق على [port]: صفحة واحدة فيها كود الأمان + رفع ملف +
 * لصق نص، ومسار /f/<token> بيخدم ملف قائمة من الذاكرة عشان الفهرسة تقراه من
 * 127.0.0.1 (مفيش حاجة بتطلع برّه الجهاز).
 */
internal class IptvQrServer(
    private val context: Context,
    private val code: String,
) {
    var onLine: ((String) -> Unit)? = null

    private val alive = AtomicBoolean(false)
    private val files = ConcurrentHashMap<String, ByteArray>()
    private var socket: ServerSocket? = null
    private var worker: Thread? = null

    fun start(): String? {
        if (alive.get()) return null
        return runCatching {
            val opened = ServerSocket()
            opened.reuseAddress = true
            opened.bind(InetSocketAddress(IPTV_QR_PORT), 8)
            socket = opened
            alive.set(true)
            worker = Thread { acceptLoop(opened) }.apply {
                isDaemon = true
                name = "iptv-qr-server"
                start()
            }
            null
        }.getOrElse { error ->
            alive.set(false)
            "مش قادر أشغل الصفحة على المنفذ $IPTV_QR_PORT — ${error.message ?: "خطأ غير معروف"}"
        }
    }

    fun stop() {
        alive.set(false)
        runCatching { socket?.close() }
        socket = null
        runCatching { worker?.interrupt() }
        worker = null
    }

    private fun acceptLoop(server: ServerSocket) {
        while (alive.get()) {
            val client = runCatching { server.accept() }.getOrNull() ?: break
            runCatching { handle(client) }
        }
    }

    private fun handle(client: Socket) {
        client.use { open ->
            runCatching { open.soTimeout = 20_000 }
            val input = BufferedInputStream(open.getInputStream())
            val head = readHead(input) ?: return
            val output = open.getOutputStream()
            val request = head.lineSequence().firstOrNull().orEmpty()
            val pieces = request.split(' ')
            if (pieces.size < 2) return
            val method = pieces[0].uppercase(Locale.ROOT)
            val target = pieces[1]

            if (method == "GET" && target.startsWith("/f/")) {
                val token = target.removePrefix("/f/").substringBefore('?')
                val body = files[token]
                if (body == null) {
                    respond(output, "text/plain; charset=utf-8", "مفيش الملف".toByteArray())
                } else {
                    respond(output, "audio/x-mpegurl; charset=utf-8", body)
                }
                return
            }

            if (method == "GET" || method == "HEAD") {
                respond(output, HTML_TYPE, page(null).toByteArray(Charsets.UTF_8))
                return
            }

            if (method != "POST") {
                respond(output, HTML_TYPE, page("✗ الطريقة مش مدعومة").toByteArray(Charsets.UTF_8))
                return
            }

            val length = head.lines()
                .firstOrNull { it.lowercase(Locale.ROOT).startsWith("content-length:") }
                ?.substringAfter(':')?.trim()?.toIntOrNull() ?: 0
            if (length <= 0 || length > MAX_BODY) {
                respond(output, HTML_TYPE, page("✗ الملف كبير أوي").toByteArray(Charsets.UTF_8))
                return
            }
            val body = ByteArray(length)
            readFully(input, body)
            val type = head.lines()
                .firstOrNull { it.lowercase(Locale.ROOT).startsWith("content-type:") }
                ?.substringAfter(':')?.trim().orEmpty()
            val form = parseForm(type, body)
            if (form.code.trim() != code) {
                respond(
                    output,
                    HTML_TYPE,
                    page("✗ كود الأمان غلط — اكتب الـ4 أرقام اللي على الشاشة").toByteArray(Charsets.UTF_8),
                )
                return
            }
            val line = runCatching { apply(form) }
                .getOrElse { error -> "✗ حصل خطأ: ${error.message ?: "غير معروف"}" }
            onLine?.invoke(line)
            respond(output, HTML_TYPE, page(line).toByteArray(Charsets.UTF_8))
        }
    }

    private fun apply(form: QrForm): String {
        val file = form.files.firstOrNull()
        if (file != null && file.bytes.isNotEmpty()) {
            val label = file.name.ifBlank { "قائمة من الموبايل" }
            return savePlaylist(file.bytes, label)
        }
        return applyText(form.text)
    }

    private fun applyText(raw: String): String {
        val text = raw.trim()
        if (text.isEmpty()) return "✗ مفيش نص ولا ملف — الزق حاجة الأول"
        if (text.startsWith("#EXTM3U", ignoreCase = true) || text.contains("#EXTINF", ignoreCase = true)) {
            return savePlaylist(text.toByteArray(Charsets.UTF_8), "قائمة من الموبايل")
        }
        val lower = text.lowercase(Locale.ROOT)
        if (lower.startsWith("http://") || lower.startsWith("https://")) {
            if (lower.contains("get.php") || lower.contains("player_api.php")) {
                val candidate = IptvImport.parse(text).firstOrNull()
                    ?: return "✗ مش قادر أطلع يوزر وباسورد من الرابط ده"
                return saveXtream(candidate)
            }
            val url = text.lineSequence().map { it.trim() }.firstOrNull { it.isNotEmpty() }
                ?: return "✗ مفيش رابط"
            return savePlaylistUrl(url, "قائمة من الموبايل")
        }
        val candidates = IptvImport.parse(text)
        if (candidates.isNotEmpty()) {
            var added = 0
            var last = ""
            for (candidate in candidates) {
                last = saveXtream(candidate)
                if (last.startsWith("✓")) added += 1
            }
            return if (added > 0) {
                "✓ اتضاف $added من ${candidates.size} — $last"
            } else {
                last
            }
        }
        return "✗ مش عارف نوعه — حط رابط M3U، أو get.php?username=&password=، أو host,user,pass"
    }

    private fun savePlaylistUrl(url: String, label: String): String = runBlocking {
        withContext(Dispatchers.IO) {
            if (!IptvRepository.isSupportedUrl(url)) return@withContext "✗ الرابط لازم يبدأ بـ http:// أو https://"
            val source = IptvSources.addM3u(context, label, url)
                ?: return@withContext "✗ مش قادر أسجل القائمة"
            when (val result = IptvRepository.build(context, url, source.id) { _, _ -> }) {
                is IptvBuildResult.Ok -> buildLine(source, result)
                is IptvBuildResult.Error -> {
                    IptvSources.remove(context, source.id)
                    "✗ ${result.message}"
                }
            }
        }
    }

    private fun savePlaylist(bytes: ByteArray, label: String): String = runBlocking {
        withContext(Dispatchers.IO) {
            val token = "f" + System.currentTimeMillis().toString(36)
            files[token] = bytes
            savePlaylistUrl("http://127.0.0.1:$IPTV_QR_PORT/f/$token", label)
        }
    }

    private fun saveXtream(candidate: XtreamCandidate): String = runBlocking {
        withContext(Dispatchers.IO) {
            when (val test = XtreamProbe.test(candidate.host, candidate.user, candidate.password)) {
                is XtreamTest.Error -> "✗ ${candidate.host} — ${test.message}"
                is XtreamTest.Ok -> {
                    val source = IptvSources.addXtream(
                        context = context,
                        name = "",
                        rawHost = candidate.host,
                        user = candidate.user,
                        password = candidate.password,
                    )
                    if (source == null) {
                        "✗ مش قادر أحفظ الحساب على الجهاز"
                    } else {
                        val indexed = XtreamSource.index(
                            context = context,
                            sourceId = source.id,
                            rawHost = candidate.host,
                            user = candidate.user,
                            password = candidate.password,
                        ) { _, _ -> }
                        when (indexed) {
                            is XtreamSource.Result.Ok ->
                                "✓ اتضاف «${source.name}» — ${indexed.total} قناة"
                            is XtreamSource.Result.Error -> {
                                IptvSources.remove(context, source.id)
                                "✗ ${indexed.message}"
                            }
                        }
                    }
                }
            }
        }
    }

    private fun buildLine(source: IptvSource, result: IptvBuildResult.Ok): String =
        "✓ اتضافت «${source.name}» — ${result.summary.total} قناة في ${result.summary.groups.size} جروب"

    private fun readHead(input: InputStream): String? {
        val buffer = ByteArrayOutputStream(2048)
        var matched = 0
        while (buffer.size() < 32 * 1024) {
            val value = input.read()
            if (value < 0) return null
            buffer.write(value)
            matched = when {
                (matched == 0 || matched == 2) && value == 13 -> matched + 1
                (matched == 1 || matched == 3) && value == 10 -> matched + 1
                value == 13 -> 1
                else -> 0
            }
            if (matched == 4) return String(buffer.toByteArray(), Charsets.ISO_8859_1)
        }
        return null
    }

    private fun readFully(input: InputStream, target: ByteArray) {
        var read = 0
        while (read < target.size) {
            val step = input.read(target, read, target.size - read)
            if (step <= 0) break
            read += step
        }
    }

    private fun respond(output: OutputStream, type: String, body: ByteArray) {
        val header = "HTTP/1.1 200 OK\r\nContent-Type: $type\r\nContent-Length: ${body.size}\r\n" +
            "Cache-Control: no-store\r\nConnection: close\r\n\r\n"
        output.write(header.toByteArray(Charsets.ISO_8859_1))
        output.write(body)
        output.flush()
    }

    private fun parseForm(type: String, body: ByteArray): QrForm {
        if (type.lowercase(Locale.ROOT).startsWith("multipart/form-data")) {
            val boundary = type.substringAfter("boundary=", "").trim().trim('"')
            if (boundary.isEmpty()) return QrForm("", emptyList())
            return parseMultipart(boundary, String(body, Charsets.ISO_8859_1))
        }
        val text = String(body, Charsets.UTF_8)
        val values = LinkedHashMap<String, String>()
        text.split('&').forEach { pair ->
            if (pair.isBlank()) return@forEach
            val cut = pair.indexOf('=')
            if (cut < 0) return@forEach
            values[decode(pair.substring(0, cut))] = decode(pair.substring(cut + 1))
        }
        return QrForm(values["code"].orEmpty(), emptyList(), values["text"].orEmpty())
    }

    private fun parseMultipart(boundary: String, raw: String): QrForm {
        val marker = "--$boundary"
        val values = LinkedHashMap<String, String>()
        val files = ArrayList<QrPart>()
        raw.split(marker).forEach { chunk ->
            if (chunk.isBlank()) return@forEach
            val split = chunk.indexOf("\r\n\r\n")
            if (split < 0) return@forEach
            val head = chunk.substring(0, split)
            var content = chunk.substring(split + 4)
            if (content.endsWith("\r\n")) content = content.dropLast(2)
            val name = head.substringAfter("name=\"", "").substringBefore('"')
            val filename = head.substringAfter("filename=\"", "").substringBefore('"')
            if (name.isEmpty()) return@forEach
            if (filename.isNotEmpty()) {
                files.add(QrPart(filename, content.toByteArray(Charsets.ISO_8859_1)))
            } else {
                values[name] = String(content.toByteArray(Charsets.ISO_8859_1), Charsets.UTF_8)
            }
        }
        return QrForm(values["code"].orEmpty(), files, values["text"].orEmpty())
    }

    private fun decode(value: String): String =
        runCatching { URLDecoder.decode(value, "UTF-8") }.getOrDefault(value)

    private fun page(result: String?): String {
        val status = result.orEmpty()
        val colour = when {
            status.startsWith("✓") -> "#16a34a"
            status.startsWith("✗") -> "#dc2626"
            else -> "#92400e"
        }
        val box = if (status.isEmpty()) {
            ""
        } else {
            "<div class='box'>" + escape(status) + "</div>"
        }
        return "<!doctype html><html lang='ar' dir='rtl'><head><meta charset='utf-8'>" +
            "<meta name='viewport' content='width=device-width,initial-scale=1'>" +
            "<title>استيراد قنوات — Espi TV</title><style>" +
            "body{margin:0;background:#0b1220;color:#e8eaf1;font-family:system-ui,'Segoe UI',sans-serif;padding:18px}" +
            "h1{font-size:20px;color:#e0b64d;margin:0 0 6px}" +
            "p{font-size:13px;color:#9aa4bd;margin:4px 0 14px;line-height:1.6}" +
            "label{display:block;font-size:13px;margin:12px 0 4px;color:#c8cee0}" +
            "input,textarea{width:100%;box-sizing:border-box;background:#141d33;color:#e8eaf1;" +
            "border:1px solid #2a3652;border-radius:8px;padding:10px;font-size:14px}" +
            "textarea{min-height:110px;direction:ltr;text-align:left}" +
            "button{width:100%;margin-top:14px;padding:12px;border:0;border-radius:8px;" +
            "background:#e0b64d;color:#0b1220;font-size:16px;font-weight:700}" +
            ".box{background:#141d33;border:1px solid #2a3652;border-radius:10px;padding:12px;" +
            "font-size:14px;color:" + colour + ";line-height:1.7}" +
            ".code{font-size:22px;letter-spacing:6px;color:#e0b64d}" +
            "</style></head><body><h1>استيراد قنوات — Espi TV</h1>" +
            "<p>الصفحة دي شغالة على التلفزيون نفسه، ومحتاجة إن الموبايل يبقى على نفس شبكة الواي فاي." +
            " اكتب كود الأمان اللي على الشاشة، وبعدين ارفع ملف قائمة أو الزق رابط/بيانات حساب.</p>" +
            box +
            "<form method='post' action='/add' enctype='multipart/form-data'>" +
            "<label>كود الأمان</label>" +
            "<input name='code' inputmode='numeric' maxlength='4' value='" + code + "'>" +
            "<label>ملف قائمة — M3U / M3U8 / TXT / JSON</label>" +
            "<input type='file' name='file'>" +
            "<label>أو الزق هنا: رابط M3U، أو host,user,pass، أو يوزر وباس وهوست</label>" +
            "<textarea name='text' placeholder='http://host:port/get.php?username=…&amp;password=…'></textarea>" +
            "<button type='submit'>أضف ✓</button></form></body></html>"
    }

    private fun escape(value: String): String = value
        .replace("&", "&amp;")
        .replace("<", "&lt;")
        .replace(">", "&gt;")

    private class QrPart(val name: String, val bytes: ByteArray)

    private class QrForm(val code: String, val files: List<QrPart>, val text: String = "")

    private companion object {
        const val HTML_TYPE = "text/html; charset=utf-8"
        const val MAX_BODY = 8 * 1024 * 1024
    }
}
