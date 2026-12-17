#!/usr/bin/env python3
# 0.88.0 — patches for existing files (audio player wiring).
import pathlib, re, sys

ROOT = pathlib.Path('.').resolve()
UI = ROOT / 'app/src/main/java/com/saqoula/tv/ui'


def read(path):
    return path.read_text(encoding='utf-8')


def write(path, text):
    path.parent.mkdir(parents=True, exist_ok=True)
    path.write_text(text, encoding='utf-8')


def patch(path, pairs):
    text = read(path)
    for old, new in pairs:
        count = text.count(old)
        if count != 1:
            print(f'!! {path.name}: expected 1 got {count}: {old[:80]!r}')
            sys.exit(1)
        text = text.replace(old, new)
    write(path, text)
    print('ok', path.name, len(text))


# build.gradle.kts: media3-session + version bump above main
bp = ROOT / 'app/build.gradle.kts'
bt = read(bp)
old_dep = 'implementation("androidx.media3:media3-ui:1.4.1")'
if 'media3-session' not in bt:
    if bt.count(old_dep) != 1:
        print('!! media3-ui dependency not found')
        sys.exit(1)
    bt = bt.replace(old_dep, old_dep + '\n    implementation("androidx.media3:media3-session:1.4.1")')
mcode = re.search(r'versionCode = (\d+)', bt)
mname = re.search(r'versionName = "(\d+)\.(\d+)\.(\d+)"', bt)
if not mcode or not mname:
    print('!! version fields not found')
    sys.exit(1)
code = int(mcode.group(1)) + 1
cur = (int(mname.group(1)), int(mname.group(2)), int(mname.group(3)))
target = (0, 88, 0)
if cur >= target:
    target = (cur[0], cur[1], cur[2] + 1)
new_name = '%d.%d.%d' % target
bt = re.sub(r'versionCode = \d+', 'versionCode = %d' % code, bt, count=1)
bt = re.sub(r'versionName = "[^"]+"', 'versionName = "%s"' % new_name, bt, count=1)
write(bp, bt)
print('ok build.gradle.kts', new_name, code)

# AndroidManifest.xml: FGS permissions + AudioPlaybackService
mp = ROOT / 'app/src/main/AndroidManifest.xml'
mt = read(mp)
if 'AudioPlaybackService' not in mt:
    perms_anchor = '    <uses-permission android:name="android.permission.POST_NOTIFICATIONS" />'
    if mt.count(perms_anchor) != 1:
        print('!! manifest permission anchor not found')
        sys.exit(1)
    mt = mt.replace(
        perms_anchor,
        perms_anchor + '\n\n'
        '    <!-- 0.88.0: تشغيل الصوت في الخلفية بإشعار MediaSession -->\n'
        '    <uses-permission android:name="android.permission.FOREGROUND_SERVICE" />\n'
        '    <uses-permission android:name="android.permission.FOREGROUND_SERVICE_MEDIA_PLAYBACK" />',
    )
    provider_anchor = '        <provider\n            android:name="androidx.core.content.FileProvider"'
    if mt.count(provider_anchor) != 1:
        print('!! manifest provider anchor not found')
        sys.exit(1)
    mt = mt.replace(
        provider_anchor,
        '        <!-- 0.88.0: خدمة المشغّل الصوتي (MediaSession + إشعار + خلفية) -->\n'
        '        <service\n'
        '            android:name=".audio.AudioPlaybackService"\n'
        '            android:exported="false"\n'
        '            android:foregroundServiceType="mediaPlayback">\n'
        '            <intent-filter>\n'
        '                <action android:name="androidx.media3.session.MediaSessionService" />\n'
        '            </intent-filter>\n'
        '        </service>\n\n'
        + provider_anchor,
    )
    write(mp, mt)
    print('ok AndroidManifest.xml')

# AudioBar.kt: الضغط على الشريط يفتح المشغل الكامل + عزل الوقت LTR
patch(UI / 'AudioBar.kt', [
    (
        '            .border(1.dp, Gold.copy(alpha = 0.45f), shape),\n',
        '            .border(1.dp, Gold.copy(alpha = 0.45f), shape)\n'
        '            .clickable { AudioPlayback.requestOpenPlayer() },\n',
    ),
    (
        '    return "$position / $total"',
        '    return ltr("$position / $total")',
    ),
])

# Controls.kt: شيل شريط NowPlayingBar القديم المكرر
cp = UI / 'Controls.kt'
ct = read(cp)
marker = '/** شريط السورة أو الإذاعة اللي بتشتغل دلوقتي'
idx = ct.find(marker)
if idx >= 0:
    ct = ct[:idx].rstrip() + '\n'
    write(cp, ct)
    print('ok Controls.kt (removed NowPlayingBar)', len(ct))

# QuranScreen.kt
patch(UI / 'QuranScreen.kt', [
    (
        'import androidx.compose.runtime.DisposableEffect\n',
        '',
    ),
    (
        'import com.saqoula.tv.data.Moshaf\n',
        'import com.saqoula.tv.data.AudioKind\n'
        'import com.saqoula.tv.data.AudioPlayback\n'
        'import com.saqoula.tv.data.AudioTrack\n'
        'import com.saqoula.tv.data.Moshaf\n',
    ),
    (
        '    DisposableEffect(Unit) {\n        onDispose { SaqoulaAudio.stop() }\n    }\n\n',
        '',
    ),
    (
        '''    val surahs = remember(moshaf, suwar) {
        val names = suwar.associateBy { it.id }
        moshaf?.surahs.orEmpty().distinct().sorted().mapNotNull { id ->
            val name = names[id]?.name ?: return@mapNotNull null
            Surah(id, name)
        }
    }
''',
        '''    val surahs = remember(moshaf, suwar) {
        val names = suwar.associateBy { it.id }
        moshaf?.surahs.orEmpty().distinct().sorted().mapNotNull { id ->
            val name = names[id]?.name ?: return@mapNotNull null
            Surah(id, name)
        }
    }
    // 0.88.0: قايمة سور القارئ كلها في المشغّل الموحّد (قائمة تشغيل جاهزة).
    val queue = remember(moshaf, surahs, reciter) {
        val target = moshaf
        val reciterName = reciter?.name.orEmpty()
        if (target == null) {
            emptyList()
        } else {
            surahs.map { item ->
                val url = QuranRepository.surahUrl(target, item.id)
                AudioTrack(
                    key = url,
                    title = "سورة ${item.name}",
                    subtitle = reciterName,
                    url = url,
                    kind = AudioKind.QURAN,
                )
            }
        }
    }
''',
    ),
    (
        '''                                if (target != null) {
                                    val url = QuranRepository.surahUrl(target, surah.id)
                                    SurahRow(
                                        index = index,
                                        surah = surah,
                                        playing = SaqoulaAudio.isPlaying(url),
                                        onPlay = {
                                            SaqoulaAudio.toggle(
                                                key = url,
                                                title = "سورة ${surah.name}",
                                                subtitle = reciter.name,
                                                url = url,
                                            )
                                        },
                                    )
                                }
''',
        '''                                if (target != null) {
                                    val url = QuranRepository.surahUrl(target, surah.id)
                                    SurahRow(
                                        index = index,
                                        surah = surah,
                                        playing = AudioPlayback.isPlaying(url),
                                        onPlay = {
                                            AudioPlayback.playList(queue, index)
                                            AudioPlayback.requestOpenPlayer()
                                        },
                                    )
                                }
''',
    ),
    (
        '''            if (SaqoulaAudio.state != null) {
                Spacer(Modifier.height(4.dp))
                NowPlayingBar()
            }
''',
        '''            Spacer(Modifier.height(2.dp))
            AudioBar()
''',
    ),
])

# RecitersScreen.kt
patch(UI / 'RecitersScreen.kt', [
    (
        'import com.saqoula.tv.data.AudioPlayback\n',
        'import com.saqoula.tv.data.AudioKind\nimport com.saqoula.tv.data.AudioPlayback\n',
    ),
    (
        '''            AudioTrack(
                key = url,
                title = "سورة $surahName — " + repairArabicText(reciter.name),
                subtitle = moshaf?.name,
                url = url,
            )
''',
        '''            AudioTrack(
                key = url,
                title = "سورة $surahName — " + repairArabicText(reciter.name),
                subtitle = moshaf?.name,
                url = url,
                kind = AudioKind.QURAN,
            )
''',
    ),
    (
        '''                            onPlay = {
                                if (url != null) AudioPlayback.playList(queue, index)
                            },
''',
        '''                            onPlay = {
                                if (url != null) {
                                    AudioPlayback.playList(queue, index)
                                    AudioPlayback.requestOpenPlayer()
                                }
                            },
''',
    ),
])

# RadioScreen.kt
patch(UI / 'RadioScreen.kt', [
    (
        'import com.saqoula.tv.data.AudioPlayback\n',
        'import com.saqoula.tv.data.AudioKind\nimport com.saqoula.tv.data.AudioPlayback\n',
    ),
    (
        '''                subtitle = if (radio.name.contains("إذاعة")) "إذاعة • بث مباشر" else "قارئ • بث مباشر",
                url = radio.url,
            )
''',
        '''                subtitle = if (radio.name.contains("إذاعة")) "إذاعة • بث مباشر" else "قارئ • بث مباشر",
                url = radio.url,
                kind = AudioKind.RADIO,
            )
''',
    ),
    (
        '                            onPlay = { AudioPlayback.playList(queue, index) },',
        '''                            onPlay = {
                                AudioPlayback.playList(queue, index)
                                AudioPlayback.requestOpenPlayer()
                            },''',
    ),
])

# EbtihalatScreen.kt
patch(UI / 'EbtihalatScreen.kt', [
    (
        'import com.saqoula.tv.data.AudioPlayback\n',
        'import com.saqoula.tv.data.AudioKind\nimport com.saqoula.tv.data.AudioPlayback\n',
    ),
    (
        '''                subtitle = track.reciter,
                url = track.url,
            )
''',
        '''                subtitle = track.reciter,
                url = track.url,
                kind = AudioKind.EBTH,
            )
''',
    ),
    (
        '                            onPlay = { AudioPlayback.playList(queue, index) },',
        '''                            onPlay = {
                                AudioPlayback.playList(queue, index)
                                AudioPlayback.requestOpenPlayer()
                            },''',
    ),
])

# IbtihalatScreen.kt
patch(UI / 'IbtihalatScreen.kt', [
    (
        'import com.saqoula.tv.data.AudioPlayback\n',
        'import com.saqoula.tv.data.AudioKind\nimport com.saqoula.tv.data.AudioPlayback\n',
    ),
    (
        '''                                subtitle = active.name,
                                url = track.url,
                            )
''',
        '''                                subtitle = active.name,
                                url = track.url,
                                kind = AudioKind.EBTH,
                            )
''',
    ),
    (
        '                                onToggle = { AudioPlayback.playList(queue, index) },',
        '''                                onToggle = {
                                    AudioPlayback.playList(queue, index)
                                    AudioPlayback.requestOpenPlayer()
                                },''',
    ),
])

# WaazScreen.kt
patch(UI / 'WaazScreen.kt', [
    (
        'import com.saqoula.tv.data.AudioPlayback\n',
        'import com.saqoula.tv.data.AudioKind\nimport com.saqoula.tv.data.AudioPlayback\n',
    ),
    (
        '''                subtitle = ownerOf[lecture.url],
                url = lecture.url,
            )
''',
        '''                subtitle = ownerOf[lecture.url],
                url = lecture.url,
                kind = AudioKind.WAAZ,
            )
''',
    ),
    (
        '                            onPlay = { AudioPlayback.playList(queue, index) },',
        '''                            onPlay = {
                                AudioPlayback.playList(queue, index)
                                AudioPlayback.requestOpenPlayer()
                            },''',
    ),
])

# MainActivity.kt: Screen.AudioPlayer + openRequest + background playback
patch(ROOT / 'app/src/main/java/com/saqoula/tv/MainActivity.kt', [
    (
        'import com.saqoula.tv.ui.AboutScreen\n',
        'import com.saqoula.tv.ui.AboutScreen\nimport com.saqoula.tv.ui.AudioPlayerScreen\n',
    ),
    (
        '''    /** 0.81.0: المشغل — شاشة كاملة مستقلة (route) بدل Dialog، والطلب في PlayerLaunch. */
    data object Player : Screen()
''',
        '''    /** 0.81.0: المشغل — شاشة كاملة مستقلة (route) بدل Dialog، والطلب في PlayerLaunch. */
    data object Player : Screen()

    /** 0.88.0: المشغل الصوتي الموحّد (قرآن / ابتهالات / إذاعات). */
    data object AudioPlayer : Screen()
''',
    ),
    (
        '            is Screen.Player -> listOf("player")\n',
        '            is Screen.Player -> listOf("player")\n            is Screen.AudioPlayer -> listOf("audioplayer")\n',
    ),
    (
        '            "player" -> Screen.Player\n',
        '            "player" -> Screen.Player\n            "audioplayer" -> Screen.AudioPlayer\n',
    ),
    (
        '''    // الصوت بيتقفل لما التطبيق يخرج من الشاشة: مفيش تشغيل في الخلفية ولا Service.
    override fun onStop() {
        SaqoulaAudio.stop()
        super.onStop()
    }
''',
        '''    // 0.88.0: التشغيل الصوتي بيكمل في الخلفية عن طريق AudioPlaybackService (MediaSession).
''',
    ),
    (
        '    var playerReturn by remember { mutableStateOf<Screen>(Screen.Home) }\n',
        '''    var playerReturn by remember { mutableStateOf<Screen>(Screen.Home) }
    // 0.88.0: المشغل الصوتي الموحّد — أي شاشة تطلب فتحه من AudioPlayback.requestOpenPlayer.
    var audioReturn by remember { mutableStateOf<Screen>(Screen.Home) }
    val audioOpenRequest = AudioPlayback.openRequest
    LaunchedEffect(audioOpenRequest) {
        if (audioOpenRequest > 0 && screen != Screen.AudioPlayer) {
            audioReturn = screen
            screen = Screen.AudioPlayer
        }
    }
''',
    ),
    (
        '''            is Screen.Player -> {
                PlayerLaunch.active = null
''',
        '''            is Screen.AudioPlayer -> audioReturn
            is Screen.Player -> {
                PlayerLaunch.active = null
''',
    ),
    (
        '''            // 0.81.0: المشغل شاشة كاملة من الحافة للحافة — مفيش Dialog ولا حواف.
''',
        '''            is Screen.AudioPlayer -> AudioPlayerScreen(
                onBack = { screen = audioReturn },
            )

            // 0.81.0: المشغل شاشة كاملة من الحافة للحافة — مفيش Dialog ولا حواف.
''',
    ),
    (
        '        if (screen !is Screen.Player) {\n            SaqoulaIsland(onOpenRoute = openRoute, modifier = Modifier.zIndex(50f))\n        }',
        '        if (screen !is Screen.Player && screen !is Screen.AudioPlayer) {\n            SaqoulaIsland(onOpenRoute = openRoute, modifier = Modifier.zIndex(50f))\n        }',
    ),
])

print('ALL OK')

# remove temporary workflow helper files in the same commit
for rel in ('.github/workflows/_audio-player.yml', '.github/workflows/_audio-player.py'):
    p = ROOT / rel
    if p.exists():
        p.unlink()
print('cleanup ok')
