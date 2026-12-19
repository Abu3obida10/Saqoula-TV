#!/usr/bin/env python3
"""0.92.0 IPTV: instant search (no hang), real channel counts, player headers + auto fallback.

Runs on the repo checkout (GitHub Actions). Every edit must apply exactly once,
otherwise the workflow fails and nothing is pushed.
"""
import pathlib, re, sys

ROOT = pathlib.Path(__file__).resolve().parent.parent
done, miss = [], []

def text(rel):
    return (ROOT / rel).read_text(encoding="utf-8")

def save(rel, s):
    (ROOT / rel).write_text(s, encoding="utf-8")

def sub(rel, old, new, label):
    s = text(rel)
    n = s.count(old)
    if n != 1:
        miss.append("%s (%d matches)" % (label, n))
        print("MISS", label, n)
        return False
    save(rel, s.replace(old, new, 1))
    done.append(label)
    print("OK", label)
    return True

# 1) bump version from whatever is on main right now
rel = "app/build.gradle.kts"
s = text(rel)
m = re.search(r"versionCode = (\d+)", s)
code = int(m.group(1)) + 1 if m else None
if m:
    s = s.replace(m.group(0), "versionCode = %d" % code, 1)
m2 = re.search(r'versionName = "(\d+)\.(\d+)\.(\d+)"', s)
name = "%s.%s.%d" % (m2.group(1), m2.group(2), int(m2.group(3)) + 1) if m2 else None
if m2:
    s = s.replace(m2.group(0), 'versionName = "%s"' % name, 1)
if code and name:
    save(rel, s)
    print("VERSION", code, name)
else:
    miss.append("version")

SEARCH = "app/src/main/java/com/saqoula/tv/data/IptvSearch.kt"
REPO = "app/src/main/java/com/saqoula/tv/data/IptvRepository.kt"
ACCT = "app/src/main/java/com/saqoula/tv/data/IptvAccounts.kt"
PLAYER = "app/src/main/java/com/saqoula/tv/ui/TvPlayerScreen.kt"
SCREEN = "app/src/main/java/com/saqoula/tv/ui/IptvScreen.kt"

# 2) IptvSearch: no per-character regex, fast ASCII path, fold once per name
sub(
    SEARCH,
    '    private val diacritics = Regex("[\\\\u064B-\\\\u065F\\\\u0670\\\\u0640]")',
    '    private val spaces = Regex("\\\\s+")\n\n'
    "    // Diacritics check by code point instead of a Regex per character.\n"
    "    private fun isDiacritic(code: Int): Boolean =\n"
    "        code in 0x064B..0x065F || code == 0x0670 || code == 0x0640\n\n"
    "    private fun isLatin(text: String): Boolean {\n"
    "        for (ch in text) if (ch.code > 0x7F) return false\n"
    "        return true\n"
    "    }",
    "search-helpers",
)
sub(
    SEARCH,
    "            if (diacritics.matches(mapped.toString())) continue",
    "            if (isDiacritic(ch.code)) continue",
    "search-diimit",
)
sub(
    SEARCH,
    '        return out.toString().replace(Regex("\\\\s+"), " ").trim()',
    '        return out.toString().replace(spaces, " ").trim()',
    "search-spaces",
)
sub(
    SEARCH,
    "        if (name.contains(query, ignoreCase = true)) return true\n        val foldedName = fold(name)",
    "        if (name.contains(query, ignoreCase = true)) return true\n"
    "        // Latin names: plain comparison, no Arabic folding, no regex.\n"
    "        if (isLatin(name) && isLatin(query)) {\n"
    "            val plain = name.lowercase(Locale.ROOT)\n"
    "                .replace('-', ' ').replace('_', ' ').replace('/', ' ')\n"
    "            if (plain.contains(query.lowercase(Locale.ROOT))) return true\n"
    "            if (queryTokens.isEmpty()) return false\n"
    "            val words = plain.split(' ').filter { it.isNotBlank() }\n"
    "            return queryTokens.all { tok ->\n"
    "                words.any { w -> w == tok || w.startsWith(tok) || (tok.length >= 3 && tok.startsWith(w)) }\n"
    "            }\n"
    "        }\n"
    "        val foldedName = fold(name)",
    "search-latin",
)
sub(
    SEARCH,
    "        val nameKeyTokens = ChannelIptvBridge.keyOf(name).split(' ').filter { it.isNotBlank() }",
    "        val nameKeyTokens = foldedName.split(' ').filter { it.isNotBlank() }",
    "search-reuse-fold",
)

# 3) IptvRepository: real search cap + counts from the index itself
sub(
    REPO,
    "    const val MAX_SEARCH_HITS = MAX_CHANNELS",
    "    const val MAX_SEARCH_HITS = 20_000",
    "max-search-hits",
)
sub(
    REPO,
    '        val total = json.optInt("total")',
    "        // Shown count = records actually in the index (offsets file: 8 bytes each).\n"
    "        val indexedTotal = (offsets.length() / 8L).toInt()\n"
    '        val total = if (indexedTotal > 0) indexedTotal else json.optInt("total")',
    "real-total",
)

# 4) IptvAccounts: per-source search cap instead of 1.5M
sub(
    ACCT,
    '    const val PWD_PLACEHOLDER = "__pally_pwd__"',
    '    const val PWD_PLACEHOLDER = "__pally_pwd__"\n\n'
    "    // Max hits collected from one source when searching.\n"
    "    private const val SEARCH_PER_SOURCE = 2_000",
    "search-cap-const",
)
sub(
    ACCT,
    "                size = IptvRepository.MAX_SEARCH_HITS,",
    "                size = SEARCH_PER_SOURCE,",
    "search-cap-use",
)

# 5) Player: real-player headers (UA + Referer + Origin)
sub(
    PLAYER,
    "        val http = DefaultHttpDataSource.Factory()\n"
    '            .setUserAgent("SaqoulaTV/0.63")\n'
    "            .setConnectTimeoutMs(15_000)",
    "        val http = DefaultHttpDataSource.Factory()\n"
    "            .setUserAgent(PLAYER_USER_AGENT)\n"
    "            .setDefaultRequestProperties(refererHeaders(clean))\n"
    "            .setConnectTimeoutMs(15_000)",
    "player-headers",
)

sub(
    PLAYER,
    "private const val MAX_ATTEMPTS = 6",
    "private const val MAX_ATTEMPTS = 12",
    "max-attempts",
)

sub(
    PLAYER,
    "private data class PlayerOption(",
    "// 0.92.0: shown while another server for the same channel is being tried.\n"
    'private const val TRYING_OTHER_SOURCE = "\u0627\u0644\u0642\u0646\u0627\u0629 \u0645\u0634 \u0634\u063a\u0627\u0644\u0629 \u062f\u0644\u0648\u0642\u062a\u064a \u2014 \u0628\u0646\u062f\u0648\u0651\u0631 \u0639\u0644\u0649 \u0633\u064a\u0631\u0641\u0631 \u062a\u0627\u0646\u064a"\n\n'
    "// 0.92.0: real player user agent instead of the app name alone.\n"
    "private const val PLAYER_USER_AGENT =\n"
    '    "Mozilla/5.0 (Linux; Android 11; Android TV) AppleWebKit/537.36 (KHTML, like Gecko) " +\n'
    '        "Chrome/120.0.0.0 Safari/537.36 SaqoulaTV/0.92"\n\n'
    "// Referer/Origin from the same host as the stream URL.\n"
    "private fun refererHeaders(raw: String): Map<String, String> {\n"
    "    val uri = runCatching { Uri.parse(raw.trim()) }.getOrNull() ?: return emptyMap()\n"
    "    val scheme = uri.scheme ?: return emptyMap()\n"
    "    val host = uri.host ?: return emptyMap()\n"
    '    if (!scheme.startsWith("http") || host.isBlank()) return emptyMap()\n'
    '    val origin = scheme + "://" + host\n'
    '    return mapOf("Referer" to origin + "/", "Origin" to origin)\n'
    "}\n\n"
    "// Same URL over the other scheme (http <-> https).\n"
    "private fun swappedScheme(raw: String): String? {\n"
    "    val url = raw.trim()\n"
    "    return when {\n"
    '        url.startsWith("http://", ignoreCase = true) -> "https://" + url.substring(7)\n'
    '        url.startsWith("https://", ignoreCase = true) -> "http://" + url.substring(8)\n'
    "        else -> null\n"
    "    }\n"
    "}\n\n"
    "private data class PlayerOption(",
    "player-helpers",
)

# 6) Source plan: every source plus its other-scheme variant
sub(
    PLAYER,
    "        StreamHealth.rank(context, base.distinctBy { it.url })\n    }",
    "        val ranked = StreamHealth.rank(context, base.distinctBy { it.url })\n"
    "        val expanded = ArrayList<PlayerSource>(ranked.size * 2)\n"
    "        ranked.forEach { item ->\n"
    "            expanded.add(item)\n"
    "            swappedScheme(item.url)?.let { alt ->\n"
    "                if (expanded.none { it.url == alt }) {\n"
    '                    expanded.add(PlayerSource(item.label + " " + alt.substringBefore(":"), alt))\n'
    "                }\n"
    "            }\n"
    "        }\n"
    "        expanded\n"
    "    }",
    "plan-variants",
)

# 7) Try every alternative before showing any error (403 included)
sub(
    PLAYER,
    "                if (overlayAllowed()) {\n"
    "                    errorHint = DEFAULT_ERROR_HINT\n"
    "                    errorText = playbackErrorText(error)\n"
    "                }",
    "                // 0.92.0: network/HTTP errors (403...) try the other servers first.\n"
    "                val moreTries = sourceIndex + 1 < plan.size && sourceIndex + 1 < maxTries\n"
    "                if (!codec && moreTries) {\n"
    "                    failedSource(\n"
    '                        if (httpStatus != null) "HTTP " + httpStatus else playbackErrorText(error),\n'
    "                    )\n"
    "                    errorText = TRYING_OTHER_SOURCE\n"
    '                    errorHint = "\u0628\u0646\u062f\u0648\u0651\u0631 \u0639\u0644\u0649 \u0633\u064a\u0631\u0641\u0631 \u062a\u0627\u0646\u064a \u0644\u0646\u0641\u0633 \u0627\u0644\u0642\u0646\u0627\u0629"\n'
    "                    return\n"
    "                }\n"
    "                if (overlayAllowed()) {\n"
    "                    errorHint = DEFAULT_ERROR_HINT\n"
    "                    errorText = playbackErrorText(error)\n"
    "                }",
    "player-fallback",
)

# 8) Alternatives come from every source, not only the current one
sub(
    SCREEN,
    "    val page = runCatching {\n"
    "        IptvRepository.page(\n"
    "            context = context,\n"
    "            sourceId = row.sourceId,\n"
    "            groupId = IptvRepository.ALL_GROUPS,\n"
    "            query = base,\n"
    "            start = 0,\n"
    "            size = 60,\n"
    "        )\n"
    "    }.getOrNull() ?: return listOf(primary)\n"
    "    val out = ArrayList<com.saqoula.tv.data.PlayerSource>(4)\n"
    "    page.channels.forEach { channel ->\n"
    "        if (channelBaseName(channel.name) != base) return@forEach\n"
    "        val url = IptvSources.playUrl(context, IptvRow(channel, row.sourceId, row.slot))\n"
    "        if (url.isNotBlank() && out.none { it.url == url }) {\n"
    "            out.add(com.saqoula.tv.data.PlayerSource(channel.name, url))\n"
    "        }\n"
    "    }",
    "    // 0.92.0: same channel from every active source, current source first.\n"
    "    val out = ArrayList<com.saqoula.tv.data.PlayerSource>(8)\n"
    "    val order = ArrayList<String>(8)\n"
    "    order.add(row.sourceId)\n"
    "    runCatching {\n"
    "        IptvSources.list(context)\n"
    "            .filter { it.active && it.id != row.sourceId }\n"
    "            .forEach { order.add(it.id) }\n"
    "    }\n"
    "    for (sourceId in order) {\n"
    "        val page = runCatching {\n"
    "            IptvRepository.page(\n"
    "                context = context,\n"
    "                sourceId = sourceId,\n"
    "                groupId = IptvRepository.ALL_GROUPS,\n"
    "                query = base,\n"
    "                start = 0,\n"
    "                size = 40,\n"
    "            )\n"
    "        }.getOrNull() ?: continue\n"
    "        page.channels.forEach { channel ->\n"
    "            if (channelBaseName(channel.name) != base) return@forEach\n"
    "            val url = IptvSources.playUrl(context, IptvRow(channel, sourceId, row.slot))\n"
    "            if (url.isNotBlank() && out.none { it.url == url }) {\n"
    "                out.add(com.saqoula.tv.data.PlayerSource(channel.name, url))\n"
    "            }\n"
    "        }\n"
    "        if (out.size >= 12) break\n"
    "    }",
    "sibling-all-sources",
)

print("DONE", len(done), "MISS", len(miss))
if miss:
    print("FAILED:", "; ".join(miss))
    sys.exit(1)
