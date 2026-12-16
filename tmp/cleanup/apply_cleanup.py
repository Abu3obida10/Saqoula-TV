import re, pathlib, sys

root = pathlib.Path(sys.argv[1] if len(sys.argv) > 1 else '.')
tv = root / 'app/src/main/java/com/saqoula/tv'


def read(p):
    return (tv / p).read_text(encoding='utf-8')


def write(p, s):
    (tv / p).write_text(s, encoding='utf-8')


def drop_imports(s, names):
    out = []
    for line in s.split('\n'):
        m = re.match(r'^\s*import\s+([\w.]+)\s*$', line)
        if m and m.group(1).split('.')[-1] in names:
            continue
        out.append(line)
    return '\n'.join(out)


def drop_decls(s, names):
    lines = s.split('\n')
    out = []
    for ln in lines:
        m = re.match(r'^\s*(?:const\s+)?(?:val|var)\s+(\w+)\b', ln)
        if m and m.group(1) in names:
            if out and out[-1].strip().startswith('/**') and out[-1].strip().endswith('*/'):
                out.pop()
            continue
        out.append(ln)
    return '\n'.join(out)


DECL_NEXT = re.compile(
    r'^\s*(?:@|/\*\*|\*|private\s|internal\s|public\s|override\s|suspend\s|const\s|val\s|var\s|fun\s|object\s|class\s|data\s|sealed\s|enum\s|typealias\s|import\s|package\s|companion\s)')


def drop_fun(s, name):
    lines = s.split('\n')
    for idx, ln in enumerate(lines):
        if re.match(r'^\s*(?:private\s+|internal\s+)?fun\s+' + name + r'\s*\(', ln):
            start = idx
            j = idx - 1
            while j >= 0 and (lines[j].strip().startswith('*') or lines[j].strip().startswith('/**')):
                start = j
                j -= 1
            opened = False
            depth = 0
            end = None
            k = idx
            while k < len(lines):
                code = re.sub(r'"(?:[^"\\]|\\.)*"', '""', lines[k])
                delta = code.count('{') - code.count('}')
                if not opened:
                    if '{' in code:
                        opened = True
                        depth = delta
                        if depth <= 0:
                            end = k
                            break
                    else:
                        nxt = k + 1
                        while nxt < len(lines) and lines[nxt].strip() == '':
                            nxt += 1
                        if nxt >= len(lines) or lines[nxt].strip().startswith('}') or DECL_NEXT.match(lines[nxt]):
                            end = k
                            break
                else:
                    depth += delta
                    if depth <= 0:
                        end = k
                        break
                k += 1
            if end is None:
                raise SystemExit('unterminated function: ' + name)
            del lines[start:end + 1]
            if start < len(lines) and lines[start].strip() == '':
                del lines[start]
            return '\n'.join(lines)
    raise SystemExit('fun not found: ' + name)


def squeeze_blank(s):
    return re.sub(r'\n{3,}', '\n\n', s)


# ---- Theme.kt ----
p = 'ui/theme/Theme.kt'
s = read(p)
s = drop_imports(s, {'LinearEasing', 'Spring', 'spring'})
s = drop_decls(s, {'Warning', 'MICRO', 'ROW_DP', 'TAB_DP', 'ICON_DP', 'LOGO_DP',
                   'CONTENT_HEIGHT_DP', 'shimmer', 'accelerate', 'linear', 'focusSpring',
                   'borderWidth', 'ringColor', 'haloColor', 'minTargetDp', 'Grid', 'S64'})
if 'val S32' not in s:
    s = s.replace('    val S48 = 48.dp', '    val S32 = 32.dp\n    val S48 = 48.dp')
s = squeeze_blank(s)
write(p, s)

# ---- TvSafe.kt ----
p = 'ui/TvSafe.kt'
s = read(p)
s = drop_decls(s, {'TV_SAFE_WIDTH_DP', 'SAFE_CONTENT_HEIGHT_DP', 'SAFE_CONTENT_WIDTH_DP'})
s = drop_fun(s, 'overflows')
for a, b in [('- 108 (overscan) - 47 (', '- 24 (هامش) - 47 ('),
             ('= 923 - 108 - 47 - 12 = 756dp', '= 923 - 24 - 47 - 12 = 840dp'),
             ('= 756dp', '= 840dp'),
             ('1533dp', '1617dp'), ('815dp', '899dp'),
             ('108dp', '24dp'), ('54dp', '12dp')]:
    s = s.replace(a, b)
s = re.sub(r'/\*\* حافتين مقطوعتين[^\n]*\*/', '/** هامش الأمان 12 فوق + 12 تحت. */', s)
s = squeeze_blank(s)
write(p, s)

# ---- MediaScreen.kt ----
p = 'ui/MediaScreen.kt'
s = read(p)
s = drop_imports(s, {'VideoView'})
s = drop_fun(s, 'clockText')
s = squeeze_blank(s)
write(p, s)

# ---- Motion.kt ----
p = 'ui/Motion.kt'
s = read(p)
s = drop_imports(s, {'background', 'RoundedCornerShape', 'clip', 'Shape', 'CardNavyHigh'})
s = squeeze_blank(s)
write(p, s)

# ---- spacing unification ----
SPACE = {'4': 'S4', '8': 'S8', '12': 'S12', '16': 'S16', '24': 'S24', '32': 'S32', '48': 'S48', '64': 'S64'}
SPACING_FILES = ['ui/AllAppsScreen.kt', 'ui/AboutScreen.kt', 'ui/ArticleScreen.kt',
                 'ui/WeatherDetailScreen.kt', 'ui/MatchDetailsScreen.kt', 'ui/StandingsScreen.kt',
                 'ui/TopScorersScreen.kt', 'ui/GoalsAssistsScreen.kt']
for p in SPACING_FILES:
    s = read(p)
    s = re.sub(r'\b(4|8|12|16|24|32|48|64)\.dp', lambda m: 'SaqoulaSpace.' + SPACE[m.group(1)], s)
    if 'import com.saqoula.tv.ui.theme.SaqoulaSpace' not in s:
        s = s.replace('import com.saqoula.tv.ui.theme.',
                      'import com.saqoula.tv.ui.theme.SaqoulaSpace\nimport com.saqoula.tv.ui.theme.', 1)
    write(p, s)

print('ok')
