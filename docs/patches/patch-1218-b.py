import os, re, glob, json

root = 'app/src/main/java/com/saqoula/tv/ui'
log = []

AUTOFIT = r'''package com.saqoula.tv.ui

import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.sp
import androidx.tv.material3.Text

/**
 * 0.90.3 — نص بسطر واحد من غير قص: لما النص ما يدخلش في المساحة، الخط بيصغر
 * لوحده خطوة خطوة لحد 8sp بدل ما يتقطع بثلاث نقط. أي حقل ناقص سطره يختفي من
 * الشاشة (المستدعي مش بينادي على النص أصلًا).
 */
@Composable
fun AutoSizeText(
    text: String,
    modifier: Modifier = Modifier,
    color: Color = Color.Unspecified,
    fontSize: TextUnit = TextUnit.Unspecified,
    fontStyle: FontStyle? = null,
    fontWeight: FontWeight? = null,
    fontFamily: FontFamily? = null,
    letterSpacing: TextUnit = TextUnit.Unspecified,
    textDecoration: TextDecoration? = null,
    textAlign: TextAlign? = null,
    lineHeight: TextUnit = TextUnit.Unspecified,
    overflow: TextOverflow = TextOverflow.Ellipsis,
    softWrap: Boolean = true,
    maxLines: Int = Int.MAX_VALUE,
    onTextLayout: ((TextLayoutResult) -> Unit)? = null,
) {
    var current by remember(text, fontSize, maxLines) { mutableStateOf(fontSize) }
    Text(
        text = text,
        modifier = modifier,
        color = color,
        fontSize = current,
        fontStyle = fontStyle,
        fontWeight = fontWeight,
        fontFamily = fontFamily,
        letterSpacing = letterSpacing,
        textDecoration = textDecoration,
        textAlign = textAlign,
        lineHeight = lineHeight,
        overflow = overflow,
        softWrap = softWrap,
        maxLines = maxLines,
        onTextLayout = { layout ->
            onTextLayout?.invoke(layout)
            if (layout.didOverflowWidth && current.isSpecified && current.value > 8f) {
                current = (current.value - 1f).sp
            }
        },
    )
}
'''


def find_text_calls(src):
    calls = []
    i = 0
    n = len(src)
    while i < n:
        if src.startswith('//', i):
            j = src.find('\n', i)
            i = n if j < 0 else j + 1
            continue
        if src.startswith('/*', i):
            j = src.find('*/', i + 2)
            i = n if j < 0 else j + 2
            continue
        if src.startswith('"""', i):
            j = src.find('"""', i + 3)
            i = n if j < 0 else j + 3
            continue
        c = src[i]
        if c == '"':
            j = i + 1
            while j < n:
                if src[j] == '\\':
                    j += 2
                    continue
                if src[j] == '"':
                    j += 1
                    break
                j += 1
            i = j
            continue
        if c == "'":
            j = i + 1
            while j < n:
                if src[j] == '\\':
                    j += 2
                    continue
                if src[j] == "'":
                    j += 1
                    break
                j += 1
            i = j
            continue
        if src.startswith('Text(', i):
            prev = src[i - 1] if i > 0 else ' '
            if not (prev.isalnum() or prev == '_' or prev == '.'):
                depth = 1
                j = i + 5
                while j < n and depth > 0:
                    if src.startswith('//', j):
                        k = src.find('\n', j)
                        j = n if k < 0 else k + 1
                        continue
                    if src.startswith('/*', j):
                        k = src.find('*/', j + 2)
                        j = n if k < 0 else k + 2
                        continue
                    if src.startswith('"""', j):
                        k = src.find('"""', j + 3)
                        j = n if k < 0 else k + 3
                        continue
                    cj = src[j]
                    if cj == '"':
                        k = j + 1
                        while k < n:
                            if src[k] == '\\':
                                k += 2
                                continue
                            if src[k] == '"':
                                k += 1
                                break
                            k += 1
                        j = k
                        continue
                    if cj == "'":
                        k = j + 1
                        while k < n:
                            if src[k] == '\\':
                                k += 2
                                continue
                            if src[k] == "'":
                                k += 1
                                break
                            k += 1
                        j = k
                        continue
                    if cj == '(':
                        depth += 1
                    elif cj == ')':
                        depth -= 1
                    j += 1
                if depth == 0:
                    body = src[i + 5:j - 1]
                    if ('TextOverflow.Ellipsis' in body and 'style =' not in body
                            and 'minLines' not in body and 'fontFeatureSettings' not in body):
                        calls.append(i)
                    i = j
                    continue
        i += 1
    return calls


# 1) shared AutoSizeText
open(os.path.join(root, 'AutoFit.kt'), 'w', encoding='utf-8').write(AUTOFIT)
log.append('WROTE AutoFit.kt')

# 2) convert Ellipsis Text calls across ui files
total = 0
for path in sorted(glob.glob(os.path.join(root, '*.kt'))):
    name = os.path.basename(path)
    if name in ('AutoFit.kt', 'FixtureDetailsScreen.kt'):
        continue
    src = open(path, encoding='utf-8').read()
    calls = find_text_calls(src)
    if not calls:
        continue
    for idx in reversed(calls):
        src = src[:idx] + 'AutoSizeText(' + src[idx + 5:]
    open(path, 'w', encoding='utf-8').write(src)
    total += len(calls)
    log.append('%s: converted %d' % (name, len(calls)))
log.append('TOTAL converted=%d' % total)

# 3) MatchExtras ui: remove placeholder dash from stat/result lines
p = os.path.join(root, 'MatchExtras.kt')
s = open(p, encoding='utf-8').read()
if 'if (value == null) return "—"' in s:
    s = s.replace('if (value == null) return "—"', 'if (value == null) return ""')
    log.append('OK MatchExtras.kt: stat null -> empty')
if 'if (isEmpty()) append("—")' in s:
    s = s.replace('                if (isEmpty()) append("—")\n', '')
    log.append('OK MatchExtras.kt: result dash removed')
open(p, 'w', encoding='utf-8').write(s)

# 4) match_center peek
out = ['# match_center peek']
try:
    mc = json.load(open('docs/data/match_center.json', encoding='utf-8'))
    out.append('top keys: %s' % list(mc.keys()))
    matches = mc.get('matches')
    if isinstance(matches, dict):
        out.append('matches dict len=%d sample keys=%s' % (len(matches), list(matches.keys())[:5]))
        k = list(matches.keys())[0]
        v = matches[k]
        if isinstance(v, dict):
            out.append('one match keys: %s' % list(v.keys()))
            out.append('sample: %s' % json.dumps(v, ensure_ascii=False)[:1200])
    elif isinstance(matches, list):
        out.append('matches list len=%d' % len(matches))
        if matches:
            out.append('one match keys: %s' % list(matches[0].keys()))
            out.append('sample: %s' % json.dumps(matches[0], ensure_ascii=False)[:1200])
    else:
        out.append('matches type=%s' % type(matches))
    for key in ['schema', 'note', 'updated_at', 'generated_utc']:
        if key in mc:
            out.append('%s: %s' % (key, str(mc[key])[:200]))
except Exception as e:
    out.append('err %s' % e)
open('docs/reports/mc-peek.md', 'w', encoding='utf-8').write('\n'.join(out) + '\n')

# 5) version bump
g = open('app/build.gradle.kts', encoding='utf-8').read()
m = re.search(r'versionCode\s*=\s*(\d+)', g)
code = int(m.group(1)) + 1 if m else 127
m2 = re.search(r'versionName\s*=\s*"([^"]+)"', g)
name = m2.group(1) if m2 else '0.90.2'
parts = name.split('.')
try:
    parts[-1] = str(int(parts[-1]) + 1)
except Exception:
    parts = [name, '1']
newname = '.'.join(parts)
g = re.sub(r'versionCode\s*=\s*\d+', 'versionCode = %d' % code, g, count=1)
g = re.sub(r'versionName\s*=\s*"[^"]*"', 'versionName = "%s"' % newname, g, count=1)
open('app/build.gradle.kts', 'w', encoding='utf-8').write(g)
log.append('VERSION %s (%d)' % (newname, code))

os.makedirs('docs/reports', exist_ok=True)
open('docs/reports/patch-1218-b.md', 'w', encoding='utf-8').write(
    '# Patch 1218 B — %s (%d)\n\n' % (newname, code) + '\n'.join('- ' + x for x in log) + '\n')
print('\n'.join(log))
