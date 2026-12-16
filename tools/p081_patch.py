#!/usr/bin/env python3
"""0.81.0: المشغل شاشة route كاملة + الضغط يظهر/يخفي الشرايط بس."""
import pathlib
import re
import sys

ROOT = pathlib.Path('.')


def read(rel):
    return (ROOT / rel).read_text(encoding='utf-8')


def write(rel, text):
    (ROOT / rel).write_text(text, encoding='utf-8')


def one(text, old, new):
    n = text.count(old)
    if n != 1:
        sys.exit('anchor x%d: %r' % (n, old[:120]))
    return text.replace(old, new, 1)


# ------------------------------------------------------------------
# 1) TvPlayerScreen.kt
# ------------------------------------------------------------------
rel = 'app/src/main/java/com/saqoula/tv/ui/TvPlayerScreen.kt'
t = read(rel)

t = one(
    t,
    'import android.net.Uri\n',
    'import android.app.Activity\nimport android.net.Uri\n',
)
t = one(
    t,
    'import androidx.compose.ui.viewinterop.AndroidView\n',
    'import androidx.compose.ui.viewinterop.AndroidView\n'
    'import androidx.core.view.WindowCompat\n'
    'import androidx.core.view.WindowInsetsCompat\n'
    'import androidx.core.view.WindowInsetsControllerCompat\n',
)

# (أ) بلوك hostView/makePlayerWindowFullscreen القديم ← علم واحد بس
lines = t.split('\n')
idx = next(i for i, line in enumerate(lines) if line.strip() == 'val hostView = LocalView.current')
start = idx
while start > 0 and lines[start - 1].lstrip().startswith('//'):
    start -= 1
on_dispose = next(i for i in range(idx, len(lines)) if lines[i].strip() == 'onDispose { }')
end = on_dispose + 1
assert lines[end].strip() == '}', lines[end]
lines[start:end + 1] = [
    '    // 0.81.0: المشغل بقى شاشة route كاملة في MainActivity (مش Dialog) والتطبيق كله',
    '    // ملء الشاشة من onCreate — فمفيش أي لمس لخصائص النافذة هنا ولا updateViewLayout.',
    '    // ملء الشاشة (immersive sticky + cutout ALWAYS) بيتطبق مرة واحدة بعد أول فريم',
    '    // من onRenderedFirstFrame — مفيش أي تعديل نافذة مع الضغط ولا مع إعادة الرسم.',
    '    val fullscreenApplied = remember { booleanArrayOf(false) }',
]
t = '\n'.join(lines)

# (ب) surface state ← مرجع عادي
t = one(
    t,
    '    var surface by remember { mutableStateOf<PlayerView?>(null) }\n',
    '    // 0.81.0: مرجع عادي للـ PlayerView مش state — إظهار/إخفاء الشرايط مايعملش\n'
    '    // recomposition للـ AndroidView ولا إعادة ربط للمشغل.\n'
    '    val surfaceRef = remember { arrayOfNulls<PlayerView>(1) }\n',
)
t = one(t, '        val view = surface ?: return\n', '        val view = surfaceRef[0] ?: return\n')
t = one(
    t,
    '    LaunchedEffect(aspectIndex, surface, ready) {\n',
    '    LaunchedEffect(aspectIndex, ready) {\n',
)
t = one(t, '                    surface = this\n', '                    surfaceRef[0] = this\n')

# (ج) update = {} فاضية
lines = t.split('\n')
u = next(i for i, line in enumerate(lines) if line.strip() == 'update = { view ->')
e = next(i for i in range(u, len(lines)) if lines[i].strip() == '},')
lines[u:e + 1] = ['            update = {},']
t = '\n'.join(lines)

# (د) ربط المشغل بالعرض مرة واحدة (مش مع كل recomposition)
t = one(
    t,
    '            modifier = Modifier.fillMaxSize(),\n            update = {},\n        )\n',
    '            modifier = Modifier.fillMaxSize(),\n            update = {},\n        )\n'
    '\n'
    '        // 0.81.0: ربط المشغل بالعرض مرة واحدة لكل مشغل — من غير update.\n'
    '        DisposableEffect(exo) {\n'
    '            surfaceRef[0]?.player = exo\n'
    '            onDispose { }\n'
    '        }\n',
)

# (هـ) ملء الشاشة مرة واحدة بعد أول فريم
t = one(
    t,
    '            override fun onRenderedFirstFrame() {\n                hasFrame = true\n            }\n',
    '            override fun onRenderedFirstFrame() {\n'
    '                hasFrame = true\n'
    '                // 0.81.0: ملء الشاشة مرة واحدة بس بعد أول فريم — مش مع أي ضغطة.\n'
    '                if (!fullscreenApplied[0]) {\n'
    '                    fullscreenApplied[0] = true\n'
    '                    applyPlayerFullscreen(context)\n'
    '                }\n'
    '            }\n',
)

# (و) طلب المشغل كشاشة (PlayerLaunch) قبل تعريف TvPlayerScreen
player_launch = '''/**
 * 0.81.0: طلب فتح المشغل. المشغل بقى شاشة route كاملة في MainActivity (Screen.Player)
 * بدل Dialog — الطلب بيتحط هنا وMainActivity بتفتح الشاشة وتقرأ [PlayerLaunch.active].
 */
data class PlayerRequest(
    val title: String,
    val url: String,
    val subtitle: String? = null,
    val isLive: Boolean = true,
    val closeLabel: String = "قناة تانية",
    val subtitleUrl: String? = null,
    val sources: List<PlayerSource> = emptyList(),
)

object PlayerLaunch {
    /** طلب لسه ما اتفتحش. */
    var request by mutableStateOf<PlayerRequest?>(null)

    /** المشغل اللي على الشاشة دلوقتي. */
    var active by mutableStateOf<PlayerRequest?>(null)

    fun open(request: PlayerRequest) {
        this.request = request
    }

    fun close() {
        active = null
    }
}

'''
t = one(t, '@androidx.annotation.OptIn(UnstableApi::class)\n', player_launch + '@androidx.annotation.OptIn(UnstableApi::class)\n')

# (ز) makePlayerWindowFullscreen ← نسخة بتتطبق مرة واحدة بعد أول فريم
cut = t.index('private fun makePlayerWindowFullscreen(view: View) {')
t = t[:cut] + '''/** 0.81.0: ملء الشاشة للمشغل — immersive sticky + cutout ALWAYS، مرة واحدة بعد أول فريم. */
private fun applyPlayerFullscreen(context: Context) {
    val activity = context.findPlayerActivity() ?: return
    runCatching {
        val window = activity.window
        WindowCompat.setDecorFitsSystemWindows(window, false)
        window.attributes = window.attributes.apply {
            layoutInDisplayCutoutMode =
                WindowManager.LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_ALWAYS
        }
        WindowInsetsControllerCompat(window, window.decorView).apply {
            hide(WindowInsetsCompat.Type.systemBars())
            systemBarsBehavior =
                WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
        }
    }
}

/** المشغل ممكن يشتغل من الأكتيفيتي أو من Context ملفوف — بنطلع للأكتيفيتي. */
private fun Context.findPlayerActivity(): Activity? {
    var current: Context? = this
    while (current is android.content.ContextWrapper) {
        if (current is Activity) return current
        current = current.baseContext
    }
    return null
}
'''
write(rel, t)

# ------------------------------------------------------------------
# 2) ChannelWatchRow.kt — المشغل يفتح route بدل FullScreenOverlay
# ------------------------------------------------------------------
rel = 'app/src/main/java/com/saqoula/tv/ui/ChannelWatchRow.kt'
c = read(rel)

old_playing = '''        is WatchState.Playing -> FullScreenOverlay(onClose = { state = null }) {
            val hit = current.hit
            val siblings = current.siblings
            TvPlayerScreen(
                title = channelArabicLabel(hit.name) ?: hit.name,
                subtitle = hitSubtitle(hit),
                url = IptvSources.playUrl(context, rowOf(hit)),
                isLive = true,
                onClose = { state = null },
                sources = sourcesOf(context, hit, siblings),
                onOpenIptv = { state = WatchState.Browsing(label) },
            )
        }
'''
new_playing = '''        // 0.81.0: المشغل بقى شاشة route كاملة في MainActivity — مفيش Dialog ولا overlay
        // حوالين البث، فمافيش حواف ولا تعديل نافذة بيقطع الصورة.
        is WatchState.Playing -> {
            val hit = current.hit
            LaunchedEffect(hit) {
                PlayerLaunch.open(playerRequestOf(context, hit, current.siblings))
            }
        }
'''
c = one(c, old_playing, new_playing)

helper = '''/** 0.81.0: طلب فتح المشغل كشاشة كاملة — الرابط وكل المصادر بتتحسب مرة واحدة هنا. */
private fun playerRequestOf(
    context: Context,
    hit: ChannelHit,
    siblings: List<ChannelHit>,
): PlayerRequest = PlayerRequest(
    title = channelArabicLabel(hit.name) ?: hit.name,
    url = IptvSources.playUrl(context, rowOf(hit)),
    subtitle = hitSubtitle(hit),
    isLive = true,
    sources = sourcesOf(context, hit, siblings),
)

'''
c = one(c, 'private fun sourcesOf(\n', helper + 'private fun sourcesOf(\n')
write(rel, c)

# ------------------------------------------------------------------
# 3) MainActivity.kt — Screen.Player route + التوجيه
# ------------------------------------------------------------------
rel = 'app/src/main/java/com/saqoula/tv/MainActivity.kt'
m = read(rel)

m = one(
    m,
    'import com.saqoula.tv.ui.PlatformsScreen\n',
    'import com.saqoula.tv.ui.PlatformsScreen\n'
    'import com.saqoula.tv.ui.PlayerLaunch\n'
    'import com.saqoula.tv.ui.TvPlayerScreen\n',
)

m = one(
    m,
    '    data class Channels(val matchChannel: String) : Screen()\n}',
    '    data class Channels(val matchChannel: String) : Screen()\n'
    '\n'
    '    /** 0.81.0: المشغل — شاشة كاملة مستقلة (route) بدل Dialog، والطلب في PlayerLaunch. */\n'
    '    data object Player : Screen()\n'
    '}',
)

m = one(
    m,
    '            is Screen.Channels -> listOf("channels", screen.matchChannel)\n',
    '            is Screen.Channels -> listOf("channels", screen.matchChannel)\n'
    '            is Screen.Player -> listOf("player")\n',
)

m = one(
    m,
    '            "channels" -> Screen.Channels(saved.getOrElse(1) { "" })\n',
    '            "channels" -> Screen.Channels(saved.getOrElse(1) { "" })\n'
    '            "player" -> Screen.Player\n',
)

m = one(
    m,
    '    val openRoute: (String) -> Unit = { route ->\n',
    '    // 0.81.0: المشغل شاشة route مستقلة. زر «شاهد» بيسيب طلب في PlayerLaunch،\n'
    '    // وهنا بنفتح Screen.Player ونحفظ الشاشة اللي هنرجع لها لما نقفل.\n'
    '    var playerReturn by remember { mutableStateOf<Screen>(Screen.Home) }\n'
    '    val playerRequest = PlayerLaunch.request\n'
    '    LaunchedEffect(playerRequest) {\n'
    '        if (playerRequest != null) {\n'
    '            playerReturn = screen\n'
    '            PlayerLaunch.active = playerRequest\n'
    '            PlayerLaunch.request = null\n'
    '            screen = Screen.Player\n'
    '        }\n'
    '    }\n'
    '\n'
    '    val openRoute: (String) -> Unit = { route ->\n',
)

m = one(
    m,
    '            is Screen.Channels -> Screen.Home\n',
    '            is Screen.Channels -> Screen.Home\n'
    '            is Screen.Player -> {\n'
    '                PlayerLaunch.active = null\n'
    '                playerReturn\n'
    '            }\n',
)

player_branch = '''            // 0.81.0: المشغل شاشة كاملة من الحافة للحافة — مفيش Dialog ولا حواف.
            is Screen.Player -> {
                val playing = PlayerLaunch.active
                if (playing == null) {
                    LaunchedEffect(Unit) { screen = Screen.Home }
                } else {
                    TvPlayerScreen(
                        title = playing.title,
                        subtitle = playing.subtitle,
                        url = playing.url,
                        isLive = playing.isLive,
                        closeLabel = playing.closeLabel,
                        subtitleUrl = playing.subtitleUrl,
                        sources = playing.sources,
                        onOpenIptv = null,
                        onClose = {
                            PlayerLaunch.active = null
                            screen = playerReturn
                        },
                    )
                }
            }

'''
m = one(m, '            is Screen.Settings -> SettingsScreen(\n', player_branch + '            is Screen.Settings -> SettingsScreen(\n')

m = one(
    m,
    '        SaqoulaIsland(onOpenRoute = openRoute, modifier = Modifier.zIndex(50f))\n',
    '        if (screen !is Screen.Player) {\n'
    '            SaqoulaIsland(onOpenRoute = openRoute, modifier = Modifier.zIndex(50f))\n'
    '        }\n',
)
write(rel, m)

# ------------------------------------------------------------------
# 4) النسخة: +1 فوق اللي على main
# ------------------------------------------------------------------
rel = 'app/build.gradle.kts'
b = read(rel)
code = int(re.search(r'versionCode = (\d+)', b).group(1))
name = re.search(r'versionName = "([^"]+)"', b).group(1)
parts = [int(x) for x in name.split('.')]
if parts[0] == 0 and parts[1] < 81:
    new_name = '0.81.0'
else:
    parts[-1] += 1
    new_name = '.'.join(str(x) for x in parts)
b = b.replace('versionCode = %d' % code, 'versionCode = %d' % (code + 1), 1)
b = b.replace('versionName = "%s"' % name, 'versionName = "%s"' % new_name, 1)
write(rel, b)
print('version %s (%d) -> %s (%d)' % (name, code, new_name, code + 1))
print('OK')
