# -*- coding: utf-8 -*-
import io, re

UI = 'app/src/main/java/com/saqoula/tv/ui/'


def r(x):
    return io.open(x, encoding='utf-8').read()


def w(x, t):
    io.open(x, 'w', encoding='utf-8').write(t)


def sub(f, old, new, tag):
    s = r(f)
    n = s.count(old)
    if n != 1:
        raise SystemExit('MISS %s (%d)' % (tag, n))
    w(f, s.replace(old, new))
    print('ok', tag)


ts = UI + 'TvSafe.kt'
sub(ts, 'const val SAFE_INSET_DP = 54', 'const val SAFE_INSET_DP = 12', 'inset')

ma = 'app/src/main/java/com/saqoula/tv/MainActivity.kt'
sub(ma, 'import android.animation.ValueAnimator\n',
    'import android.animation.ValueAnimator\nimport android.view.WindowManager\n', 'ma1')
sub(ma, 'import androidx.compose.animation.core.tween\n',
    'import androidx.compose.animation.core.tween\nimport androidx.core.view.WindowCompat\nimport androidx.core.view.WindowInsetsCompat\nimport androidx.core.view.WindowInsetsControllerCompat\n', 'ma2')
sub(ma, '''    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
''', '''    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        // 0.37.0: شاشة كاملة حقيقية — أشرطة النظام مخفية والخلفية ممتدة تحت الحافة.
        WindowCompat.setDecorFitsSystemWindows(window, false)
        window.setFlags(
            WindowManager.LayoutParams.FLAG_LAYOUT_NO_LIMITS,
            WindowManager.LayoutParams.FLAG_LAYOUT_NO_LIMITS,
        )
        WindowInsetsControllerCompat(window, window.decorView).apply {
            hide(WindowInsetsCompat.Type.systemBars())
            systemBarsBehavior =
                WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
        }
''', 'ma3')

th = UI + 'theme/Theme.kt'
sub(th, '    private const val KEY_FONT = "font_id"', '''    private const val KEY_FONT = "font_id"
    private const val KEY_FONT_RESET_037 = "font_reset_037"''', 'th1')
sub(th, '''        themeId = SaqoulaPalettes.byId(prefs.getString(KEY_THEME, null)).id
        fontId = SaqoulaFonts.byId(prefs.getString(KEY_FONT, null)).id''', '''        themeId = SaqoulaPalettes.byId(prefs.getString(KEY_THEME, null)).id
        // 0.37.0: Cairo افتراضي لكل النصوص — مرة واحدة بنصفّر أي Amiri قديم.
        if (!prefs.getBoolean(KEY_FONT_RESET_037, false)) {
            prefs.edit()
                .putString(KEY_FONT, SaqoulaFonts.DEFAULT_ID)
                .putBoolean(KEY_FONT_RESET_037, true)
                .apply()
        }
        fontId = SaqoulaFonts.byId(prefs.getString(KEY_FONT, null)).id''', 'th2')

ip = UI + 'IptvScreen.kt'
sub(ip, 'import androidx.compose.ui.focus.onFocusChanged\n',
    'import androidx.compose.ui.focus.FocusRequester\nimport androidx.compose.ui.focus.focusRequester\nimport androidx.compose.ui.focus.onFocusChanged\n', 'ip1')
s = r(ip)
i = s.index('@Composable\nprivate fun EditorCard(')
j = s.index('\n}\n', i) + 3
new_editor = '''@Composable
private fun EditorCard(
    input: String,
    busy: Boolean,
    canCancel: Boolean,
    onInput: (String) -> Unit,
    onPaste: () -> Unit,
    onCancel: () -> Unit,
    onSubmit: () -> Unit,
) {
    // 0.37.0: «تحميل القائمة» تحت الحقل على طول، والفوكس بيبدأ عليه بالريموت.
    val loadFocus = remember { FocusRequester() }
    LaunchedEffect(Unit) {
        if (!busy) runCatching { loadFocus.requestFocus() }
    }
    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(CardNavy, RoundedCornerShape(SaqoulaRadius.M))
            .border(1.dp, Line, RoundedCornerShape(SaqoulaRadius.M))
            .padding(16.dp),
        verticalArrangement = Arrangement.Center,
    ) {
        Text(
            text = "رابط قائمة M3U",
            color = Gold,
            fontSize = 20.sp,
            fontWeight = FontWeight.Bold,
        )
        Spacer(Modifier.height(8.dp))
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .background(CardNavyHigh, RoundedCornerShape(SaqoulaRadius.S))
                .border(1.dp, Line, RoundedCornerShape(SaqoulaRadius.S))
                .padding(horizontal = 10.dp, vertical = 10.dp),
        ) {
            if (input.isBlank()) {
                Text(text = "الصق الرابط هنا (http أو https)", color = Muted, fontSize = 18.sp)
            }
            BasicTextField(
                value = input,
                onValueChange = onInput,
                singleLine = true,
                textStyle = TextStyle(color = SoftWhite, fontSize = 18.sp),
                cursorBrush = SolidColor(Gold),
                modifier = Modifier.fillMaxWidth(),
            )
        }
        Spacer(Modifier.height(10.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            ChipButton(
                label = if (busy) "بنقرا…" else "تحميل القائمة",
                modifier = Modifier.focusRequester(loadFocus),
                onAction = onSubmit,
            )
            if (!busy) {
                ChipButton(label = "لصق من الحافظة", onAction = onPaste)
                ChipButton(label = "مسح", onAction = { onInput("") })
                if (canCancel) ChipButton(label = "إلغاء", onAction = onCancel)
            }
        }
        Spacer(Modifier.height(8.dp))
        Text(
            text = if (busy) "استنى لحد ما القراءة تخلص" else "بعد التحميل القنوات بتظهر على اليمين",
            color = Muted,
            fontSize = 16.sp,
            maxLines = 1,
        )
    }
}
'''
w(ip, s[:i] + new_editor + s[j:])
print('ok iptv')

grad = 'app/build.gradle.kts'
g = r(grad)
code = int(re.search(r'versionCode = (\d+)', g).group(1))
if code < 37:
    g = re.sub(r'versionCode = \d+', 'versionCode = 37', g, count=1)
g = re.sub(r'versionName = "[^"]*"', 'versionName = "0.37.0"', g, count=1)
w(grad, g)
print('version was', code)

doc = 'docs/SAFE-HEIGHT.md'
io.open(doc, 'a', encoding='utf-8').write('''

## 0.37.0 — 12dp insets + full screen + one line per text

- Hessam 12dp (was 54), background extends under the edge, immersive activity.
- Home: 899dp = 64 + 48 + 360 + 251 + 136 + 40 (weights, no gaps).
- Every line maxLines=1 without ellipsis, font shrinks to 13sp minimum.
- Drawer 260dp, rows 36dp + 2dp gap, 13 items fit without scroll (554dp).
- Latin digits with LRI/PDI isolation, Cairo default font.
''')
print('B DONE')
