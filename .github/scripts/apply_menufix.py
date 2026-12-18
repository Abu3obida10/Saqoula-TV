#!/usr/bin/env python3
# temp: applies the 0.90.51 focus fixes and bumps the version; the workflow deletes this file.
import re
from pathlib import Path

APP = Path('app/src/main/java/com/saqoula/tv')
HOME = APP / 'ui/HomeScreen.kt'
NAV = APP / 'ui/TvNavigation.kt'
PICKER = APP / 'ui/HomeAppsRow.kt'
RADIO = APP / 'ui/QuranRadioBar.kt'
GRADLE = Path('app/build.gradle.kts')

applied = []
skipped = []


def patch(path, old, new, label, expect=1):
    p = Path(path)
    if not p.is_file():
        skipped.append('%s: file missing' % label)
        return
    src = p.read_text(encoding='utf-8')
    n = src.count(old)
    if n != expect:
        skipped.append('%s: anchor count %d (expected %d)' % (label, n, expect))
        return
    p.write_text(src.replace(old, new, 1), encoding='utf-8')
    applied.append(label)


def patch_regex(path, pattern, repl, label, expect=1):
    p = Path(path)
    if not p.is_file():
        skipped.append('%s: file missing' % label)
        return
    src = p.read_text(encoding='utf-8')
    found = re.findall(pattern, src)
    if len(found) != expect:
        skipped.append('%s: regex matches %d (expected %d)' % (label, len(found), expect))
        return
    new, _ = re.subn(pattern, repl, src, count=expect)
    p.write_text(new, encoding='utf-8')
    applied.append(label)


# ---------- 1. TvNavigation.kt ----------
TVMODAL = '''/**
 * 0.90.51: while a modal overlay (side menu, search, app picker) is open the root
 * D-pad handler stays out of the way; otherwise focus walks out of the overlay and
 * lands on the dimmed screen behind it.
 */
object TvModal {
    private val depth = androidx.compose.runtime.mutableStateOf(0)
    val isOpen: Boolean get() = depth.value > 0
    fun enter() { depth.value = depth.value + 1 }
    fun exit() { if (depth.value > 0) depth.value = depth.value - 1 }
}

'''
patch(NAV, 'object TvScrollBus {', TVMODAL + 'object TvScrollBus {', 'nav: TvModal object')
patch(
    NAV,
    'if (event.type != KeyEventType.KeyDown) return@onPreviewKeyEvent false\n',
    'if (event.type != KeyEventType.KeyDown) return@onPreviewKeyEvent false\n'
    '        if (TvModal.isOpen) return@onPreviewKeyEvent false\n',
    'nav: root D-pad guard',
)

# ---------- 2. HomeScreen imports ----------
patch(HOME, 'import androidx.compose.foundation.lazy.items\n',
      'import androidx.compose.foundation.lazy.items\n'
      'import androidx.compose.foundation.lazy.itemsIndexed\n',
      'home: import itemsIndexed')
patch(HOME, 'import androidx.compose.runtime.CompositionLocalProvider\n',
      'import androidx.compose.runtime.CompositionLocalProvider\n'
      'import androidx.compose.runtime.DisposableEffect\n',
      'home: import DisposableEffect')
patch(HOME, 'import androidx.compose.ui.focus.focusRequester\n',
      'import androidx.compose.ui.focus.focusProperties\n'
      'import androidx.compose.ui.focus.focusRequester\n',
      'home: import focusProperties')
patch(HOME, 'import androidx.compose.ui.focus.onFocusChanged\n',
      'import androidx.compose.ui.focus.onFocusChanged\n'
      'import androidx.compose.ui.input.key.Key\n'
      'import androidx.compose.ui.input.key.KeyEvent\n'
      'import androidx.compose.ui.input.key.KeyEventType\n'
      'import androidx.compose.ui.input.key.key\n'
      'import androidx.compose.ui.input.key.onPreviewKeyEvent\n'
      'import androidx.compose.ui.input.key.type\n',
      'home: import key handling')

# ---------- 3. SideMenu ----------
SIDEMENU_KEY = '''/**
 * 0.90.51: D-pad keys inside the side menu never leave it - down on the last row and
 * up on the first are swallowed, and left/right stay on the row, so the dimmed home
 * behind never takes the focus. Back still closes the menu.
 */
private fun sideMenuKey(event: KeyEvent, index: Int, lastIndex: Int): Boolean {
    if (event.type != KeyEventType.KeyDown) return false
    return when (event.key) {
        Key.DirectionDown -> index >= lastIndex
        Key.DirectionUp -> index <= 0
        Key.DirectionLeft, Key.DirectionRight -> true
        else -> false
    }
}

'''
patch(
    HOME,
    '\n@Composable\nprivate fun SideMenu(onClose: () -> Unit, onOpenRoute: (String) -> Unit) {',
    '\n' + SIDEMENU_KEY + '@Composable\nprivate fun SideMenu(onClose: () -> Unit, onOpenRoute: (String) -> Unit) {',
    'home: sideMenuKey helper',
)
patch(
    HOME,
    'private fun SideMenu(onClose: () -> Unit, onOpenRoute: (String) -> Unit) {\n'
    '    val focusRequester = remember { FocusRequester() }\n'
    '    val listState = rememberLazyListState()\n',
    'private fun SideMenu(onClose: () -> Unit, onOpenRoute: (String) -> Unit) {\n'
    '    val focusRequester = remember { FocusRequester() }\n'
    '    val listState = rememberLazyListState()\n'
    '    var menuIndex by remember { mutableStateOf(0) }\n'
    '    DisposableEffect(Unit) {\n'
    '        TvModal.enter()\n'
    '        onDispose { TvModal.exit() }\n'
    '    }\n',
    'home: SideMenu state + TvModal',
)
patch(
    HOME,
    '.background(Color(0xB3000000))\n                .clickable { onClose() },\n',
    '.background(Color(0xB3000000))\n'
    '                .clickable { onClose() }\n'
    '                .focusProperties { canFocus = false },\n',
    'home: SideMenu scrim not focusable',
)
patch(
    HOME,
    '                .padding(vertical = 8.dp),\n            verticalArrangement = Arrangement.spacedBy(2.dp),\n',
    '                .padding(vertical = 8.dp)\n'
    '                .onPreviewKeyEvent { event ->\n'
    '                    sideMenuKey(event, menuIndex, menuItems.lastIndex)\n'
    '                },\n'
    '            verticalArrangement = Arrangement.spacedBy(2.dp),\n',
    'home: SideMenu key trap',
)
patch(
    HOME,
    '                items(items = menuItems) { item ->\n'
    '                    MenuRow(\n'
    '                        item = item,\n'
    '                        modifier = if (item === menuItems.first()) {\n'
    '                            Modifier.focusRequester(focusRequester)\n'
    '                        } else {\n'
    '                            Modifier\n'
    '                        },\n',
    '                itemsIndexed(items = menuItems) { index, item ->\n'
    '                    MenuRow(\n'
    '                        item = item,\n'
    '                        index = index,\n'
    '                        onFocused = { menuIndex = it },\n'
    '                        modifier = if (index == 0) {\n'
    '                            Modifier.focusRequester(focusRequester)\n'
    '                        } else {\n'
    '                            Modifier\n'
    '                        },\n',
    'home: SideMenu indexed rows',
)
patch(
    HOME,
    'private fun MenuRow(item: MenuItem, modifier: Modifier = Modifier, onOpen: () -> Unit) {\n',
    'private fun MenuRow(\n'
    '    item: MenuItem,\n'
    '    modifier: Modifier = Modifier,\n'
    '    index: Int = -1,\n'
    '    onFocused: (Int) -> Unit = {},\n'
    '    onOpen: () -> Unit,\n'
    ') {\n',
    'home: MenuRow index param',
)
patch(
    HOME,
    '            .onFocusChanged {\n'
    '                focused = it.isFocused\n'
    '                if (it.isFocused) scope.launch { runCatching { bringIntoView.bringIntoView() } }\n'
    '            }\n',
    '            .onFocusChanged {\n'
    '                focused = it.isFocused\n'
    '                if (it.isFocused) {\n'
    '                    if (index >= 0) onFocused(index)\n'
    '                    scope.launch { runCatching { bringIntoView.bringIntoView() } }\n'
    '                }\n'
    '            }\n',
    'home: MenuRow reports focused row',
)

# ---------- 4. SearchOverlay ----------
patch(
    HOME,
    'private fun SearchOverlay(onClose: () -> Unit, onOpenRoute: (String) -> Unit) {\n'
    '    var query by remember { mutableStateOf("") }\n'
    '    val focusRequester = remember { FocusRequester() }\n',
    'private fun SearchOverlay(onClose: () -> Unit, onOpenRoute: (String) -> Unit) {\n'
    '    var query by remember { mutableStateOf("") }\n'
    '    val focusRequester = remember { FocusRequester() }\n'
    '    val resultState = rememberLazyListState()\n'
    '    rememberTvListFocus(resultState)\n'
    '    DisposableEffect(Unit) {\n'
    '        TvModal.enter()\n'
    '        onDispose { TvModal.exit() }\n'
    '    }\n',
    'home: SearchOverlay state + TvModal',
)
patch(
    HOME,
    '            .background(Color(0xE6000000))\n            .clickable { onClose() },\n',
    '            .background(Color(0xE6000000))\n'
    '            .clickable { onClose() }\n'
    '            .focusProperties { canFocus = false },\n',
    'home: search scrim not focusable',
)
patch(
    HOME,
    '                .padding(14.dp)\n                .clickable { },\n',
    '                .padding(14.dp)\n'
    '                .clickable { }\n'
    '                .focusProperties { canFocus = false },\n',
    'home: search panel dead focus out',
)
patch(
    HOME,
    '            LazyColumn(\n'
    '                modifier = Modifier\n'
    '                    .fillMaxWidth()\n'
    '                    .heightIn(max = 220.dp)\n'
    '                    .clipToBounds(),\n',
    '            LazyColumn(\n'
    '                state = resultState,\n'
    '                modifier = Modifier\n'
    '                    .fillMaxWidth()\n'
    '                    .heightIn(max = 220.dp)\n'
    '                    .clipToBounds(),\n',
    'home: search list scrolls with remote',
)

# ---------- 5. App picker overlay ----------
patch(PICKER, 'import androidx.compose.ui.focus.onFocusChanged\n',
      'import androidx.compose.ui.focus.focusProperties\n'
      'import androidx.compose.ui.focus.onFocusChanged\n',
      'picker: import focusProperties')
patch(PICKER, '.background(Color(0xF20A1220))\n            .clickable { onClose() },\n',
      '.background(Color(0xF20A1220))\n'
      '            .clickable { onClose() }\n'
      '            .focusProperties { canFocus = false },\n',
      'picker: scrim not focusable')
patch(PICKER, '                .clickable { }\n                .padding(14.dp),\n',
      '                .clickable { }\n'
      '                .focusProperties { canFocus = false }\n'
      '                .padding(14.dp),\n',
      'picker: panel dead focus out')

# ---------- 6. QuranRadioBar ----------
patch_regex(
    RADIO,
    r'(\n\s*\.background\(Color\(0x[0-9A-Fa-f]{8}\)\)\n)(\s*)(\.clickable \{ onClose\(\) \},)',
    lambda m: m.group(1) + m.group(2) + m.group(3)[:-1] + '\n' + m.group(2) + '.focusProperties { canFocus = false },',
    'radio: scrim not focusable',
)
patch_regex(
    RADIO,
    r'(\n)(\s*)(\.clickable \{ \}\n)',
    lambda m: m.group(1) + m.group(2) + m.group(3) + m.group(2) + '.focusProperties { canFocus = false }\n',
    'radio: panel dead focus out',
)
patch(
    RADIO,
    '        Text(\n'
    '            text = title,\n'
    '            color = if (focused || active) Gold else SoftWhite,\n'
    '            fontSize = 15.sp,\n'
    '            fontWeight = FontWeight.SemiBold,\n'
    '            maxLines = 1,\n'
    '            softWrap = false,\n'
    '            overflow = TextOverflow.Ellipsis,\n'
    '            modifier = Modifier.weight(1f),\n'
    '        )\n',
    '        AutoSizeText(\n'
    '            text = title,\n'
    '            color = if (focused || active) Gold else SoftWhite,\n'
    '            fontSize = 15.sp,\n'
    '            fontWeight = FontWeight.SemiBold,\n'
    '            softWrap = false,\n'
    '            modifier = Modifier.weight(1f),\n'
    '        )\n',
    'radio: no ellipsis (shrinks instead)',
)

# ---------- 7. version ----------
patch(
    GRADLE,
    '        versionCode = 174\n        versionName = "0.90.50"\n',
    '        versionCode = 175\n        versionName = "0.90.51"\n',
    'gradle: 0.90.51 (175)',
)

print('APPLIED %d' % len(applied))
for item in applied:
    print('  +', item)
print('SKIPPED %d' % len(skipped))
for item in skipped:
    print('  -', item)
