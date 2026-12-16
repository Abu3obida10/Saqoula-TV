import base64, gzip, pathlib, re

ms_b64 = """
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
hu1C3ZR6lvpzqzP/H0oxuY3qwgAA
"""
path = pathlib.Path('app/src/main/java/com/saqoula/tv/ui/MatchesScreen.kt')
path.write_text(gzip.decompress(base64.b64decode(ms_b64)).decode('utf-8'), encoding='utf-8')
print('MatchesScreen.kt written', path.stat().st_size)

# --- AppPrefs targeted changes ---
p = pathlib.Path('app/src/main/java/com/saqoula/tv/data/AppPrefs.kt')
t = p.read_text(encoding='utf-8')
old = """    val newsAlerts: Boolean = false,
    val alertSound: Boolean = true,
) {
"""
new = """    val newsAlerts: Boolean = false,
    val alertSound: Boolean = true,
    /** 0.86.0: فلتر شاشة «كل المباريات» (all · favorites · live · finished · upcoming). */
    val matchesFilter: String = "all",
) {
"""
assert old in t, 'AppPrefs field anchor'
t = t.replace(old, new, 1)
old = """    private const val KEY_NEWS_ALERTS = "news_alerts"
    private const val KEY_ALERT_SOUND = "alert_sound"
"""
new = """    private const val KEY_NEWS_ALERTS = "news_alerts"
    private const val KEY_ALERT_SOUND = "alert_sound"
    private const val KEY_MATCHES_FILTER = "matches_filter"
"""
assert old in t, 'AppPrefs key anchor'
t = t.replace(old, new, 1)
old = """    /** دقايق تنبيه المباراة قبل الانطلاق. */
    val LEAD_OPTIONS = listOf(5, 10, 15, 30)
"""
new = """    /** دقايق تنبيه المباراة قبل الانطلاق. */
    val LEAD_OPTIONS = listOf(5, 10, 15, 30)

    /** 0.86.0: مفاتيح فلاتر شاشة «كل المباريات». */
    val MATCHES_FILTERS = listOf("all", "favorites", "live", "finished", "upcoming")
"""
assert old in t, 'AppPrefs options anchor'
t = t.replace(old, new, 1)
old = """            newsAlerts = prefs.getBoolean(KEY_NEWS_ALERTS, defaults.newsAlerts),
            alertSound = prefs.getBoolean(KEY_ALERT_SOUND, defaults.alertSound),
        )
"""
new = """            newsAlerts = prefs.getBoolean(KEY_NEWS_ALERTS, defaults.newsAlerts),
            alertSound = prefs.getBoolean(KEY_ALERT_SOUND, defaults.alertSound),
            matchesFilter = prefs.getString(KEY_MATCHES_FILTER, defaults.matchesFilter)
                ?.takeIf { it in MATCHES_FILTERS } ?: defaults.matchesFilter,
        )
"""
assert old in t, 'AppPrefs load anchor'
t = t.replace(old, new, 1)
old = """    fun setAlertSound(context: Context, enabled: Boolean) {
        state = state.copy(alertSound = enabled)
        prefs(context).edit().putBoolean(KEY_ALERT_SOUND, enabled).apply()
    }
"""
new = """    fun setAlertSound(context: Context, enabled: Boolean) {
        state = state.copy(alertSound = enabled)
        prefs(context).edit().putBoolean(KEY_ALERT_SOUND, enabled).apply()
    }

    /** 0.86.0: حفظ فلتر شاشة «كل المباريات» بين الفتحات. */
    fun setMatchesFilter(context: Context, key: String) {
        val safe = if (key in MATCHES_FILTERS) key else "all"
        state = state.copy(matchesFilter = safe)
        prefs(context).edit().putString(KEY_MATCHES_FILTER, safe).apply()
    }
"""
assert old in t, 'AppPrefs setter anchor'
t = t.replace(old, new, 1)
p.write_text(t, encoding='utf-8')
print('AppPrefs.kt patched')

# --- FixturesRepository targeted changes (include results array) ---
p = pathlib.Path('app/src/main/java/com/saqoula/tv/data/FixturesRepository.kt')
t = p.read_text(encoding='utf-8')
old = """        val array: JSONArray
        val stamp: String?
        if (trimmed.startsWith("[")) {
            array = runCatching { JSONArray(trimmed) }.getOrNull() ?: return emptyList()
            stamp = null
        } else {
            val root = runCatching { JSONObject(trimmed) }.getOrNull() ?: return emptyList()
            array = root.optJSONArray("matches") ?: return emptyList()
            stamp = root.optString("updated_at").trim().ifBlank { null }
        }

        val fixtures = mutableListOf<Fixture>()
        for (index in 0 until array.length()) {
"""
new = """        val arrays = mutableListOf<JSONArray>()
        val stamp: String?
        if (trimmed.startsWith("[")) {
            val array = runCatching { JSONArray(trimmed) }.getOrNull() ?: return emptyList()
            arrays += array
            stamp = null
        } else {
            val root = runCatching { JSONObject(trimmed) }.getOrNull() ?: return emptyList()
            val matches = root.optJSONArray("matches")
            val results = runCatching { root.optJSONArray("results") }.getOrNull()
            if (matches == null && results == null) return emptyList()
            matches?.let { arrays += it }
            results?.let { arrays += it }
            stamp = root.optString("updated_at").trim().ifBlank { null }
        }

        val fixtures = mutableListOf<Fixture>()
        for (array in arrays) for (index in 0 until array.length()) {
"""
assert old in t, 'FixturesRepository parse anchor'
t = t.replace(old, new, 1)
old = """ * 0.46.0 — زاد `channel_en` و`platform` / `platform_ar` (زي «منصة شاهد»)
 * و`satellites` (قمر + تردد) زي ما وكيل البيانات بيكتبهم في fixtures.json.
 */"""
if old in t:
    t = t.replace(old, old + """
 *
 * 0.86.0 — بيقرا كمان `results` (المباريات المنتهية في آخر الأيام) جنب `matches`،
 * عشان شاشة «كل المباريات» تعرض الأيام اللي فاتت وفلتر «انتهت» يشتغل.
 */""", 1)
p.write_text(t, encoding='utf-8')
print('FixturesRepository.kt patched')

# --- version bump above whatever is on main right now ---
p = pathlib.Path('app/build.gradle.kts')
t = p.read_text(encoding='utf-8')
m_name = re.search(r'versionName\\s*=\\s*"([^"]+)"', t)
m_code = re.search(r'versionCode\\s*=\\s*(\\d+)', t)
assert m_name and m_code, 'version anchors'
name = m_name.group(1)
parts = [int(x) for x in name.split('.')] if re.fullmatch(r'\\d+\\.\\d+\\.\\d+', name) else [0, 85, 2]
if tuple(parts) <= (0, 85, 2):
    new_name = '0.86.0'
else:
    parts[2] += 1
    new_name = '.'.join(str(x) for x in parts)
new_code = int(m_code.group(1)) + 1
t = t.replace(m_name.group(0), 'versionName = "' + new_name + '"', 1)
t = t.replace(m_code.group(0), 'versionCode = ' + str(new_code), 1)
p.write_text(t, encoding='utf-8')
print('version bumped', name, '->', new_name, 'code', m_code.group(1), '->', new_code)
