import os, re

ui = 'app/src/main/java/com/saqoula/tv/ui'
log = []


def rd(name):
    return open(os.path.join(ui, name), encoding='utf-8').read()


def wr(name, s):
    open(os.path.join(ui, name), 'w', encoding='utf-8').write(s)


def rep(name, old, new, count=1):
    s = rd(name)
    if old not in s:
        log.append('SKIP ' + name + ': pattern not found -> ' + old[:50].replace('\n', ' '))
        return
    wr(name, s.replace(old, new, count))
    log.append('OK ' + name + ': ' + old[:50].replace('\n', ' '))


# 1) Standings: compressed 40dp header + fit subtitle (no ellipsis)
rep('StandingsScreen.kt', 'private val HeaderHeight = 62.dp', 'private val HeaderHeight = 40.dp')
old_sub = '''            Text(
                text = when {
                    table != null && table.season != null -> "${table.title} • موسم ${ltr(table.season.toString())}"
                    table != null -> table.title
                    restCount != null -> "$REST_LABEL • ${ltr(restCount.toString())} بطولة"
                    else -> "جداول الترتيب من طبقة البيانات"
                },
                color = Muted,
                fontSize = SubtitleSize,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f, fill = false),
            )'''
new_sub = '''            val subtitleRaw = when {
                table != null && table.season != null -> "${table.title} • موسم ${ltr(table.season.toString())}"
                table != null -> table.title
                restCount != null -> "$REST_LABEL • ${ltr(restCount.toString())} بطولة"
                else -> "جداول الترتيب من طبقة البيانات"
            }
            val subtitleFit = fitLabel(subtitleRaw, SubtitleSize)
            Text(
                text = subtitleFit.first,
                color = Muted,
                fontSize = subtitleFit.second,
                maxLines = 1,
                overflow = TextOverflow.Clip,
                modifier = Modifier.weight(1f, fill = false),
            )'''
rep('StandingsScreen.kt', old_sub, new_sub)

# 2) Athkar: sticky header (zIndex+clip) and no vertical padding
s = rd('AthkarScreen.kt')
if 'import androidx.compose.ui.zIndex' not in s:
    s = s.replace('import androidx.compose.ui.Modifier\n',
                  'import androidx.compose.ui.Modifier\nimport androidx.compose.ui.draw.clipToBounds\nimport androidx.compose.ui.zIndex\n', 1)
s = s.replace('''                    .height(HEADER_HEIGHT_DP.dp)
                    .background(DeepNavy)''', '''                    .height(HEADER_HEIGHT_DP.dp)
                    .zIndex(1f)
                    .clipToBounds()
                    .background(DeepNavy)''', 1)
s = s.replace('.padding(horizontal = SaqoulaSpace.S12, vertical = SaqoulaSpace.S8),',
              '.padding(horizontal = SaqoulaSpace.S8),', 1)
wr('AthkarScreen.kt', s)
log.append('OK AthkarScreen.kt: header sticky + padding')

# 3) WeatherDetail: solid sticky header
s = rd('WeatherDetailScreen.kt')
if 'import androidx.compose.ui.zIndex' not in s:
    s = s.replace('import androidx.compose.ui.Modifier\n',
                  'import androidx.compose.ui.Modifier\nimport androidx.compose.ui.draw.clipToBounds\nimport androidx.compose.ui.zIndex\n', 1)
if 'import com.saqoula.tv.ui.theme.DeepNavy' not in s:
    s = s.replace('import com.saqoula.tv.ui.theme.CardNavy\n',
                  'import com.saqoula.tv.ui.theme.CardNavy\nimport com.saqoula.tv.ui.theme.DeepNavy\n', 1)
s = s.replace('''                    .height(HEADER_HEIGHT_DP.dp)
                    .background(CardNavy, RoundedCornerShape(SaqoulaRadius.S))''', '''                    .height(HEADER_HEIGHT_DP.dp)
                    .zIndex(1f)
                    .clipToBounds()
                    .background(DeepNavy)''', 1)
wr('WeatherDetailScreen.kt', s)
log.append('OK WeatherDetailScreen.kt: sticky solid header')

# 4) News: hide missing source
rep('NewsScreen.kt', '''        Text(
            text = item.source ?: "مصدر غير معروف",
            color = Gold,
            fontSize = 12.sp,
            maxLines = 1,
        )''', '''        item.source?.takeIf { it.isNotBlank() }?.let { source ->
            Text(
                text = source,
                color = Gold,
                fontSize = 12.sp,
                maxLines = 1,
            )
        }''')

# 5) Media: no placeholder size
rep('MediaScreen.kt', 'if (bytes <= 0L) return "مقاس غير معروف"', 'if (bytes <= 0L) return ""')

# 6) TvPlayer: no placeholder error code
rep('TvPlayerScreen.kt', 'text = "كود الخطأ: " + (errorCode ?: "غير معروف"),',
    'text = errorCode?.let { "كود الخطأ: $it" }.orEmpty(),')

# 7) MatchExtras: remove double-bang crash risk
s = rd('MatchExtras.kt')
if 'status!!.goalsFor' in s:
    s = s.replace('status!!.goalsFor', 'status?.goalsFor ?: 0').replace('status.goalsAgainst', 'status?.goalsAgainst ?: 0')
    wr('MatchExtras.kt', s)
    log.append('OK MatchExtras.kt: removed !!')
else:
    log.append('SKIP MatchExtras.kt: no !! pattern')

# 8) Version bump above what's on main
g = open('app/build.gradle.kts', encoding='utf-8').read()
m = re.search(r'versionCode\s*=\s*(\d+)', g)
code = int(m.group(1)) + 1 if m else 126
m2 = re.search(r'versionName\s*=\s*"([^"]+)"', g)
name = m2.group(1) if m2 else '0.90.1'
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
open('docs/reports/patch-1218-a.md', 'w', encoding='utf-8').write(
    '# Patch 1218 A — %s (%d)\n\n' % (newname, code) + '\n'.join('- ' + x for x in log) + '\n')
print('\n'.join(log))
