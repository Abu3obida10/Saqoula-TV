#!/usr/bin/env python3
# 0.48.0 -- إصلاح «رسالة الخطأ الكاذبة» في شاشة تشغيل القناة (app/ بس).
# بيلف على anchors ثابتة؛ لو أي anchor مش موجود بيقف قبل الـcommit.
import re
import sys
from pathlib import Path

ROOT = Path(__file__).resolve().parent.parent
KT = ROOT / "app/src/main/java/com/saqoula/tv/ui/TvPlayerScreen.kt"
GRADLE = ROOT / "app/build.gradle.kts"

src = KT.read_text(encoding="utf-8")
if "Ø" in src:
    sys.exit("encoding mojibake in source")


def sub(old, new, count=1):
    global src
    found = src.count(old)
    if found != count:
        sys.exit("anchor not matched (" + str(found) + "): " + repr(old[:70]))
    src = src.replace(old, new, count)


# 1) imports
sub(
    r'''import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.exoplayer.hls.HlsMediaSource
''',
    r'''import androidx.media3.exoplayer.DefaultRenderersFactory
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.exoplayer.hls.HlsMediaSource
import androidx.media3.exoplayer.mediacodec.MediaCodecSelector
''',
)

# 2) دالة اختيار الديكودر البرمجي (top level)
sub(
    r'''private fun playbackErrorText(error: PlaybackException): String = when (error.errorCode) {''',
    r'''/** 0.48.0: الديكودرات البرمجية زي c2.android / OMX.google — بديل لما الهاردوير يفشل. */
private fun isSoftwareDecoder(name: String): Boolean {
    val lower = name.lowercase(Locale.US)
    return lower.startsWith("c2.android") ||
        lower.startsWith("omx.google") ||
        lower.contains("sw.decoder") ||
        lower.contains("software")
}

private fun playbackErrorText(error: PlaybackException): String = when (error.errorCode) {''',
)

# 3) المشغّل بيتعاد بناؤه بديكودر برمجي لما نحتاج
sub(
    r'''    val trackSelector = remember { DefaultTrackSelector(context) }
    val exo = remember(url) { ExoPlayer.Builder(context).setTrackSelector(trackSelector).build() }
''',
    r'''    val trackSelector = remember { DefaultTrackSelector(context) }
    // 0.48.0: لو الهاردوير مش قادر يفك التشفير، بنعيد بناء المشغّل بديكودر برمجي
    // بدل ما نعلن فشل على طول. بيحصل مرة واحدة بس.
    var software by remember(url) { mutableStateOf(false) }
    val exo = remember(url, software) {
        val renderers = DefaultRenderersFactory(context).setEnableDecoderFallback(true)
        if (software) {
            renderers.setMediaCodecSelector(
                MediaCodecSelector { mimeType, secure, tunneling ->
                    MediaCodecSelector.DEFAULT.getDecoderInfos(mimeType, secure, tunneling)
                        .sortedBy { info -> if (isSoftwareDecoder(info.name)) 0 else 1 }
                },
            )
        }
        ExoPlayer.Builder(context, renderers).setTrackSelector(trackSelector).build()
    }
''',
)

# 4) حالة الفشل الحقيقية
sub(
    r'''    var errorText by remember(url) { mutableStateOf<String?>(null) }
''',
    r'''    var errorText by remember(url) { mutableStateOf<String?>(null) }
    var errorCode by remember(url) { mutableStateOf<String?>(null) }
    var showCode by remember { mutableStateOf(false) }
    var hasFrame by remember(url) { mutableStateOf(false) }
    var retries by remember(url) { mutableStateOf(0) }
''',
)

# 5) متى يحق للرسالة تظهر + كود الخطأ الحقيقي
sub(
    r'''    fun togglePlay() {
''',
    r'''    // 0.48.0: الرسالة بتظهر بس لو التشغيل ميت فعلًا. طول ما فيه صورة على الشاشة
    // أو اللاعب شغال/جاهز، مفيش رسالة — بنحاول في الخلفية بدل ما نقفل المتعة.
    fun overlayAllowed(): Boolean {
        val width = runCatching { exo.videoSize.width }.getOrDefault(0)
        val playing = runCatching { exo.isPlaying }.getOrDefault(false)
        val state = runCatching { exo.playbackState }.getOrDefault(Player.STATE_IDLE)
        return width <= 0 || (!playing && state != Player.STATE_READY)
    }

    fun errorCodeLine(error: PlaybackException): String =
        error.errorCodeName + " (" + error.errorCode + ")"

    fun togglePlay() {
''',
)

# 6) رجوع يقفل الرسالة ويسيب القناة شغالة
sub(
    r'''    BackHandler {
        if (chromeVisible) {
            chromeVisible = false
        } else {
            onClose()
        }
    }
''',
    r'''    BackHandler {
        if (errorText != null) {
            // «رجوع» يقفل الرسالة ويسيب القناة شغالة لو الصورة لسه موجودة.
            if (hasFrame || runCatching { exo.isPlaying }.getOrDefault(false)) {
                errorText = null
            } else {
                onClose()
            }
        } else if (chromeVisible) {
            chromeVisible = false
        } else {
            onClose()
        }
    }
''',
)

# 7) تصفير الحالة مع كل تحضير
sub(
    r'''        SaqoulaAudio.stop()
        errorText = null
        ready = false
''',
    r'''        SaqoulaAudio.stop()
        errorText = null
        showCode = false
        if (attempt == 0) {
            hasFrame = false
            retries = 0
        }
        ready = false
''',
)

# 8) مهلة 8 ثواني من غير أول فريم = التشغيل اتعلّق فعلًا
sub(
    r'''        exo.setMediaSource(source)
        exo.playWhenReady = true
        exo.prepare()
    }
''',
    r'''        exo.setMediaSource(source)
        exo.playWhenReady = true
        exo.prepare()

        // 0.48.0: مفيش أول فريم في 8 ثواني = التشغيل اتعلّق فعلًا (مش مجرد بطء).
        delay(8_000)
        if (!hasFrame && errorText == null) {
            if (!software) {
                software = true
                attempt += 1
            } else {
                errorCode = errorCode ?: "NO_FIRST_FRAME_8S"
                errorText = "مفيش صورة ظهرت من القناة دي — يمكن البث واقف دلوقتي"
            }
        }
    }
''',
)

# 9) listener: حالة + أول فريم
sub(
    r'''            override fun onPlaybackStateChanged(playbackState: Int) {
                if (playbackState == Player.STATE_READY) ready = true
                if (playbackState == Player.STATE_ENDED) isPlaying = false
            }
''',
    r'''            override fun onPlaybackStateChanged(playbackState: Int) {
                if (playbackState == Player.STATE_READY) {
                    ready = true
                    // رجع يشتغل: الرسالة تتشال لوحدها.
                    if (errorText != null && exo.isPlaying) errorText = null
                }
                if (playbackState == Player.STATE_ENDED) isPlaying = false
            }

            override fun onRenderedFirstFrame() {
                hasFrame = true
            }
''',
)

# 10) onPlayerError: صامت لو فيه صورة، وديكودر برمجي قبل إعلان الفشل
sub(
    r'''            override fun onPlayerError(error: PlaybackException) {
                errorText = playbackErrorText(error)
            }
''',
    r'''            override fun onPlayerError(error: PlaybackException) {
                errorCode = errorCodeLine(error)
                val picture = hasFrame ||
                    runCatching { exo.videoSize.width }.getOrDefault(0) > 0
                if (picture) {
                    // الصورة على الشاشة: ممنوع تطلع رسالة. retry صامت مرة، وبعده ديكودر برمجي.
                    if (retries == 0) {
                        retries = 1
                        attempt += 1
                        return
                    }
                    if (retries < 2 && !software) {
                        retries = 2
                        software = true
                        attempt += 1
                        return
                    }
                } else if (!software) {
                    // مفيش صورة خالص: جرّب الديكودر البرمجي مرة قبل ما تعلن فشل.
                    software = true
                    attempt += 1
                    return
                }
                if (overlayAllowed()) errorText = playbackErrorText(error)
            }
''',
)

# 11) أول فريم من مقاس الفيديو في حلقة النص ثانية
sub(
    r'''            if (ready) {
                positionMs = exo.currentPosition
''',
    r'''            if (ready) {
                if (!hasFrame && runCatching { exo.videoSize.width }.getOrDefault(0) > 0) {
                    hasFrame = true
                }
                positionMs = exo.currentPosition
''',
)

# 12) زر «معلومات» في الشريط بيعرض كود الخطأ الحقيقي
sub(
    r'''        parts.add("الجودة $qualityChoice")
        parts.add("العرض ${PLAYER_ASPECTS[aspectIndex]}")
''',
    r'''        parts.add("الجودة $qualityChoice")
        parts.add("العرض ${PLAYER_ASPECTS[aspectIndex]}")
        if (software) parts.add("ديكودر برمجي")
        val code = errorCode
        if (code != null) parts.add("كود الخطأ $code")
''',
)

# 13) رسالة الخطأ: قابلة للإخفاء + معلومات + الفوكس على «متابعة» لو الصورة شغالة
start = src.index("        val problem = errorText")
end = src.index("        } else if (!ready) {")
if start >= end:
    sys.exit("overlay block not found")
overlay = r'''        val problem = errorText
        if (problem != null) {
            Column(
                modifier = Modifier
                    .align(Alignment.Center)
                    .background(CardNavy, RoundedCornerShape(SaqoulaRadius.M))
                    .border(1.dp, Line, RoundedCornerShape(SaqoulaRadius.M))
                    .padding(horizontal = 24.dp, vertical = 18.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                Text(
                    text = problem,
                    color = AlertRedSoft,
                    fontSize = 18.sp,
                    fontWeight = FontWeight.Bold,
                    textAlign = TextAlign.Center,
                )
                Text(
                    text = if (hasFrame) {
                        "الصورة لسه على الشاشة — تقدر تسيبها وتكمل، أو تجرّب من الأول"
                    } else {
                        "مفيش صورة وصلت من المصدر — جرّب تاني أو اختار $closeLabel"
                    },
                    color = Muted,
                    fontSize = 13.sp,
                    textAlign = TextAlign.Center,
                )
                if (showCode) {
                    Text(
                        text = "كود الخطأ: " + (errorCode ?: "غير معروف"),
                        color = Gold,
                        fontSize = 12.sp,
                        textAlign = TextAlign.Center,
                    )
                }
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    if (hasFrame) {
                        ChipButton(
                            label = "متابعة",
                            modifier = Modifier.focusRequester(listFocus),
                            onAction = { errorText = null },
                        )
                        ChipButton(
                            label = "حاول تاني",
                            onAction = {
                                errorText = null
                                attempt += 1
                            },
                        )
                        ChipButton(label = closeLabel, onAction = onClose)
                    } else {
                        ChipButton(
                            label = "حاول تاني",
                            modifier = Modifier.focusRequester(listFocus),
                            onAction = {
                                errorText = null
                                attempt += 1
                            },
                        )
                        ChipButton(label = closeLabel, onAction = onClose)
                    }
                    ChipButton(label = "معلومات", onAction = { showCode = true })
                }
            }
'''
src = src[:start] + overlay + src[end:]

# 14) UA + رقم النسخة
sub(r'''setUserAgent("SaqoulaTV/0.47")''', r'''setUserAgent("SaqoulaTV/0.48")''')

KT.write_text(src, encoding="utf-8")

gradle = GRADLE.read_text(encoding="utf-8")
m = re.search(r"versionCode = (\d+)", gradle)
if not m:
    sys.exit("versionCode not found")
current = int(m.group(1))
newcode = max(current + 1, 48)
newname = "0." + str(newcode) + ".0"
gradle = gradle.replace("versionCode = " + str(current), "versionCode = " + str(newcode), 1)
gradle = re.sub(r'versionName = "\d+\.\d+\.\d+"', 'versionName = "' + newname + '"', gradle, count=1)
GRADLE.write_text(gradle, encoding="utf-8")

# شيل ملفات الشغل المؤقتة عشان ما تفضلش على main
for junk in [ROOT / "tools/patch_player_error.py", ROOT / ".github/workflows/fix-player-error.yml"]:
    if junk.exists():
        junk.unlink()

print("patched: versionCode " + str(current) + " -> " + str(newcode) + " (" + newname + ")")
print("lines: " + str(len(src.splitlines())))
