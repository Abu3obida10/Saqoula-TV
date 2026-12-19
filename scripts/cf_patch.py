#!/usr/bin/env python3
import re, sys, pathlib
R = pathlib.Path(__file__).resolve().parent.parent
BAD = 0

def patch(rel, pairs):
    global BAD
    p = R / rel
    t = p.read_text(encoding='utf-8')
    for old, new in pairs:
        if old not in t:
            print('NOTFOUND', rel, old[:70].replace(chr(10), ' '))
            BAD += 1
            return
        t = t.replace(old, new, 1)
    p.write_text(t, encoding='utf-8')
    print('patched', rel)

patch('app/src/main/java/com/saqoula/tv/ui/MatchChannelsScreen.kt', [
    ('val label = (channel.name ?: channel.nameAr ?: channel.nameEn)?.trim().orEmpty()',
     'val label = (cleanName(channel.name) ?: cleanName(channel.nameAr) ?: cleanName(channel.nameEn)).orEmpty().ifBlank { "قناة الماتش" }'),
    ('cleanName(channel.platform)?.let { "المنصة: $it" } ?: if (isApp) "منصة" else null',
     'cleanName(channel.platform)?.takeIf { it.lowercase() != "unknown" }?.let { "المنصة: $it" } ?: if (isApp) "منصة" else null'),
    ('channel.satellites.forEach { satellite ->',
     'val satLines = channel.satellites.mapNotNull { satellite ->'),
    ('                val line = listOfNotNull(satellite.sat, satellite.tp)\n                    .filter { it.isNotBlank() }\n                    .joinToString(" · ")\n                if (line.isNotBlank()) {\n                    AutoSizeText(\n                        text = refLtr(line),\n                        color = Muted,\n                        fontSize = 12.sp\n                    )\n                }\n            }',
     '                listOfNotNull(cleanName(satellite.sat), cleanName(satellite.tp))\n                    .joinToString(" · ")\n                    .ifBlank { null }\n            }.distinct()\n            if (satLines.isEmpty()) {\n                AutoSizeText(text = "الترددات: غير متوفر", color = Muted, fontSize = 12.sp)\n            } else {\n                satLines.forEach { line ->\n                    AutoSizeText(text = refLtr(line), color = Muted, fontSize = 12.sp)\n                }\n            }'),
    ('cleanName(fixture.venue)?.let { out.add(refLtr("الملعب: $it")) }',
     'cleanName(fixture.venue)?.takeIf { it.lowercase() != "unknown" }?.let { out.add(refLtr("الملعب: $it")) }'),
    ('cleanName(fixture.referee)?.let { out.add(refLtr("الحكم: $it")) }',
     'cleanName(fixture.referee)?.takeIf { it.lowercase() != "unknown" }?.let { out.add(refLtr("الحكم: $it")) }'),
])

patch('app/src/main/java/com/saqoula/tv/ui/ChannelWatchRow.kt', [
    ('text = "القناة مش موجودة في قوايمك",', 'text = "مفيش بدائل للقناة دي",'),
])

patch('app/src/main/java/com/saqoula/tv/data/ChannelIptvBridge.kt', [
    ('            val exact = LinkedHashMap<String, ChannelHit>()\n            val partial = LinkedHashMap<String, ChannelHit>()\n            val near = LinkedHashMap<String, ChannelHit>()\n            var bestScore = -1',
     '            val exact = LinkedHashMap<String, ChannelHit>()'),
    ('                            var score = -1\n                            for (i in queries.indices) {\n                                val value = IptvSearch.score(name, queries[i], queryTokens[i])\n                                if (value > score) score = value\n                            }\n                            if (score < 0) continue\n                            if (score > bestScore) bestScore = score',
     '                            val nameKey = keyOf(name)\n                            if (nameKey.isEmpty()) continue\n                            val nameTokens = nameKey.split(\' \').filter { it.isNotBlank() }\n                            if (queries.indices.none { strictTokens(queryTokens[it], nameTokens) }) continue'),
    ('                            val bucket = when {\n                                score >= 200 -> exact\n                                score >= MIN_COVERAGE -> partial\n                                else -> near\n                            }\n                            if (!bucket.containsKey(url)) bucket[url] = hit',
     '                            if (!exact.containsKey(url)) exact[url] = hit'),
    ('            val all = LinkedHashMap<String, ChannelHit>()\n            exact.values.forEach { all[it.url] = it }\n            partial.values.forEach { all.putIfAbsent(it.url, it) }\n            near.values.forEach { all.putIfAbsent(it.url, it) }\n            val hits = ranked(all.values)\n            when {\n                exact.isNotEmpty() || partial.isNotEmpty() -> ChannelMatch.Found(hits)\n                hits.isNotEmpty() -> ChannelMatch.Missing(hits.take(30))\n                else -> ChannelMatch.Missing(emptyList())\n            }',
     '            val hits = ranked(exact.values)\n            if (hits.isNotEmpty()) ChannelMatch.Found(hits) else ChannelMatch.Missing(emptyList())'),
    ('    /** جودة القناة من اسمها — «beIN Sports 1 FHD» ← FHD. */',
     '    private fun strictTokens(q: List<String>, n: List<String>): Boolean {\n        val extra = setOf(\n            "raw", "hq", "lq", "hevc", "h265", "h264", "fullhd", "fhd", "uhd", "4k", "8k",\n            "hd", "sd", "1080", "720", "2160", "1080p", "720p", "2160p", "backup", "alt", "ar", "en",\n        )\n        if (q.isEmpty() || n.size < q.size) return false\n        var s = 0\n        while (s < n.size && n[s] in extra) s++\n        if (n.size - s < q.size) return false\n        for (i in q.indices) {\n            val a = q[i]\n            val b = n[s + i]\n            if (a == b) continue\n            if (a.length < 4 || b.length < 4) return false\n            var d = 0\n            var x = 0\n            var y = 0\n            while (x < a.length && y < b.length) {\n                if (a[x] == b[y]) {\n                    x++\n                    y++\n                    continue\n                }\n                d++\n                if (d > 1) return false\n                if (a.length > b.length) x++ else if (b.length > a.length) y++ else {\n                    x++\n                    y++\n                }\n            }\n            if (d + (a.length - x) + (b.length - y) > 1) return false\n        }\n        var p = s + q.size\n        while (p < n.size) {\n            val t = n[p]\n            p++\n            if (t in extra) continue\n            if (t.length >= 3 && t.all { it.isDigit() }) continue\n            return false\n        }\n        return true\n    }\n\n    /** جودة القناة من اسمها — «beIN Sports 1 FHD» ← FHD. */'),
])

g = R / 'app' / 'build.gradle.kts'
t = g.read_text(encoding='utf-8')
m = re.search(r'versionCode\s*=\s*(\d+)', t)
code = max(int(m.group(1)), 183) + 1 if m else 184
t = re.sub(r'versionCode\s*=\s*\d+', 'versionCode = ' + str(code), t, count=1)
t = re.sub(r'versionName\s*=\s*"[^"]+"', 'versionName = "0.91.7"', t, count=1)
g.write_text(t, encoding='utf-8')
print('version 0.91.7', code)

for rel in ('.github/workflows/cf-diag.yml', '.github/workflows/cf-apply.yml', 'scripts/tmp_cf_diag.py', 'tmp_newline_test.txt', 'tmp_link_test.txt'):
    f = R / rel
    if f.exists():
        f.unlink()
        print('removed', rel)

print('BAD', BAD)
sys.exit(1 if BAD else 0)
