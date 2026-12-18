#!/usr/bin/env python3
import json, re, difflib, copy, pathlib, subprocess, os, collections, datetime as dt, sys

ROOT = pathlib.Path(os.environ.get("REPO_ROOT", os.getcwd()))
DATA = ROOT / "docs" / "data"

def load(p):
    return json.loads(pathlib.Path(p).read_text(encoding="utf-8"))

def git_show(spec):
    return subprocess.check_output(["git", "show", spec], cwd=ROOT, text=True)

cur = load(DATA / "fixtures.json")
res = load(DATA / "results_recent.json")
up = load(DATA / "fixtures_upcoming.json")
_old_file = os.environ.get("OLD_FIXTURES")
old = load(_old_file) if _old_file else json.loads(git_show("d0c31176935a12e4736f986eb3c0b828c3e6deeb:docs/data/fixtures.json"))
mc = load(DATA / "match_center.json")
cat = load(DATA / "channels.json")

ar_digits = str.maketrans("٠١٢٣٤٥٦٧٨٩", "0123456789")
def norm(s):
    s = (s or "").strip().translate(ar_digits).lower()
    s = re.sub(r"[\u064B-\u0652\u0640]", "", s)
    s = s.replace("أ","ا").replace("إ","ا").replace("آ","ا").replace("ى","ي").replace("ة","ه").replace("ئ","ي").replace("ؤ","و")
    s = re.sub(r"[^\w\u0600-\u06FF]+", " ", s)
    return re.sub(r"\s+", " ", s).strip()

CH_MAP = [("bein sports premier","بي إن سبورت بريميوم"),("bein sports xtra","بي إن سبورت إكسترا"),("bein sports max","بي إن سبورت ماكس"),("bein sports news","بي إن سبورت نيوز"),("beinsports","بي إن سبورت"),("bein sports","بي إن سبورت"),("shahid tv","شاهد"),("shahid","شاهد"),("ssc extra","إس إس سي إكسترا"),("ssc news","إس إس سي نيوز"),("ssc","إس إس سي"),("mbc action","إم بي سي أكشن"),("mbc masr","إم بي سي مصر"),("mbc","إم بي سي"),("dubai sports","دبي الرياضية"),("abu dhabi sports","أبوظبي الرياضية"),("ad sports","أبوظبي الرياضية"),("sharjah sports","الشارقة الرياضية"),("al kass","الكأس"),("alkass","الكأس"),("nile sports","النيل للرياضة"),("on sport","أون سبورت"),("on sports","أون سبورت"),("on time sports","أون تايم سبورت"),("time sports","تايم سبورت"),("al nahar","النهار"),("el nahar","النهار"),("dmc sports","دي إم سي سبورت"),("dmc","دي إم سي"),("cbc","سي بي سي"),("al hayah","الحياة"),("el hayah","الحياة"),("rotana","روتانا"),("sada","صدى"),("al masry","المصري"),("el masry","المصري"),("thmanyah","ثمانية"),("youtube","يوتيوب"),("facebook","فيسبوك")]
arabic_re = re.compile(r"[\u0600-\u06FF]")
def channel_ar_label(raw):
    t = (raw or "").strip()
    if not t: return None
    if arabic_re.search(t): return t
    key = t.lower()
    for latin, ar in CH_MAP:
        if key == latin or key.startswith(latin + " ") or key.startswith(latin + "-"):
            rest = t[len(latin):].strip().strip("-_ :")
            return (ar + " " + rest).strip()
    return t

def merge_key(name=None, name_ar=None, name_en=None):
    for cand in (channel_ar_label(name), name_ar, name_en, name):
        if cand and str(cand).strip():
            k = norm(str(cand)).replace("beinsports","bein sports").replace("bein sport","bein sports")
            k = re.sub(r"\b(hd|fhd|uhd|قناه|channel)\b", "", k)
            return re.sub(r"\s+", " ", k).strip()
    return None

def label_of(ch):
    for cand in (channel_ar_label(ch.get("name")), ch.get("name_ar"), ch.get("name"), ch.get("name_en")):
        if cand and str(cand).strip(): return str(cand).strip()
    return None

def ckeys(c):
    ks = set()
    for v in [c.get("channel_id"), c.get("name_ar"), c.get("name_en")] + list(c.get("aliases") or []):
        if v:
            ks.add(merge_key(name=v))
            ks.add(merge_key(name=v, name_ar=v if arabic_re.search(str(v)) else None))
    return {k for k in ks if k}
cat_by_key = {}
for c in cat.get("channels", []):
    for k in ckeys(c): cat_by_key.setdefault(k, c)
def catalog_for(*names):
    for n in names:
        if not n: continue
        k = merge_key(name=str(n))
        if k and k in cat_by_key: return cat_by_key[k]
    return None

def normalize_sat(s):
    if not isinstance(s, dict): return None
    sat = s.get("sat") or s.get("satellite") or s.get("name")
    pos = s.get("position")
    sat_full = " ".join(x for x in (sat, pos) if x) if (sat or pos) else None
    if s.get("tp") or s.get("transponder"):
        tp = s.get("tp") or s.get("transponder")
    else:
        parts = []
        f = s.get("frequency")
        if f not in (None, ""):
            f = float(f); parts.append(str(int(f)) if f == int(f) else str(f))
        if s.get("polarity"): parts.append(str(s.get("polarity")))
        if s.get("symbol_rate") not in (None, ""):
            sr = s.get("symbol_rate"); parts.append(str(int(sr)) if float(sr).is_integer() else str(sr))
        if s.get("standard"): parts.append(str(s.get("standard")))
        tp = " ".join(parts) if parts else None
    if not sat_full and not tp: return None
    out = {}
    if sat_full: out["sat"] = sat_full
    if tp: out["tp"] = tp
    return out

def dedupe_sats(sats):
    seen=set(); out=[]
    for s in sats:
        sig=(s.get("sat"), s.get("tp"))
        if sig in seen: continue
        seen.add(sig); out.append(s)
    return out

def dedupe_channels(items):
    merged, order = {}, []
    for ch in items:
        if not isinstance(ch, dict): continue
        key = merge_key(name=ch.get("name"), name_ar=ch.get("name_ar"), name_en=ch.get("name_en")) or label_of(ch)
        if not key: continue
        if key not in merged:
            c = dict(ch)
            c["satellites"] = dedupe_sats([ns for ns in (normalize_sat(s) for s in (c.get("satellites") or [])) if ns])
            merged[key] = c; order.append(key)
        else:
            ex = merged[key]
            for f in ("name","name_ar","name_en","platform","commentator","kind","channel_id"):
                if not ex.get(f) and ch.get(f): ex[f] = ch.get(f)
            sats = list(ex.get("satellites") or [])
            sats += [ns for ns in (normalize_sat(s) for s in (ch.get("satellites") or [])) if ns]
            ex["satellites"] = dedupe_sats(sats)
    return [merged[k] for k in order]

def enrich_satellites(ch):
    if ch.get("satellites"): return ch
    c = catalog_for(ch.get("name"), ch.get("name_ar"), ch.get("name_en"))
    if not c: return ch
    sats = dedupe_sats([ns for ns in (normalize_sat(s) for s in (c.get("satellites") or [])) if ns])
    if sats: ch["satellites"] = sats
    if not ch.get("channel_id") and c.get("channel_id"): ch["channel_id"] = c.get("channel_id")
    if not ch.get("kind") and c.get("kind"): ch["kind"] = c.get("kind")
    if not ch.get("platform") and c.get("platform"): ch["platform"] = c.get("platform")
    return ch

def tokens(s): return [w for w in norm(s).split() if w not in ("نادي","فريق","اس","سي","اف","سبورتينج","كلوب","fc","sc")]
def team_score(a,b):
    a,b = norm(a), norm(b)
    if not a or not b: return 0.0
    if a == b: return 1.0
    if a in b or b in a: return 0.9
    if set(tokens(a)) & set(tokens(b)): return 0.85
    return difflib.SequenceMatcher(None, a, b).ratio()

def parse_dt(s):
    try:
        d = dt.datetime.fromisoformat(s.replace("Z", "+00:00"))
        return d if d.tzinfo else d.replace(tzinfo=dt.timezone.utc)
    except Exception: return None

mc_rows = mc.get("matches", [])
MC_OVERRIDES = {("2026-12-17", "Borac Banjaluka"): ("بوراك", "ريغا")}
def find_mc(m):
    ko = parse_dt(m.get("kickoff")); home = m.get("home_ar") or m.get("home"); away = m.get("away_ar") or m.get("away")
    ov = MC_OVERRIDES.get(((m.get("kickoff") or "")[:10], m.get("home")))
    best, bs = None, 0
    for r in mc_rows:
        rk = parse_dt(r.get("kickoff_utc"))
        if ko and rk and abs((ko - rk).total_seconds()) > 36*3600: continue
        if ov and r.get("home_ar") == ov[0] and r.get("away_ar") == ov[1]: return r
        hs = team_score(home, r.get("home_ar")); as_ = team_score(away, r.get("away_ar"))
        if hs >= 0.6 and as_ >= 0.6 and hs + as_ > bs: bs, best = hs + as_, r
    return best if bs >= 1.25 else None

def clean_mc_channel(raw):
    if not raw or not isinstance(raw, str): return None
    for s in [x.strip() for x in raw.split("·")]:
        if not s or s in ("تطبيق","منصة","معلق","قناة"): continue
        if s.startswith("تطبيق ") or s.startswith("منصة "): continue
        if arabic_re.search(s) and len(s) > 2: return s
    return None

def build_from_single(m):
    ch_name, ch_ar, ch_en = m.get("channel"), m.get("channel_ar"), m.get("channel_en")
    if not (ch_name or ch_ar or ch_en): return None
    c = catalog_for(ch_name, ch_ar, ch_en)
    label = ch_ar or channel_ar_label(ch_name) or channel_ar_label(ch_en) or ch_name
    out = {"name": ch_name or label, "name_ar": label, "name_en": ch_en or (c.get("name_en") if c else None) or ch_name,
           "platform": m.get("platform_ar") or m.get("platform"), "commentator": m.get("commentator_ar") or m.get("commentator")}
    if c:
        out["channel_id"] = c.get("channel_id"); out["kind"] = c.get("kind")
        out["satellites"] = dedupe_sats([ns for ns in (normalize_sat(s) for s in (c.get("satellites") or [])) if ns])
    else:
        out["satellites"] = dedupe_sats([ns for ns in (normalize_sat(s) for s in (m.get("satellites") or [])) if ns])
    return out

def fill_row(m):
    chs = m.get("channels") if isinstance(m.get("channels"), list) else []
    if chs:
        m["channels"] = dedupe_channels([enrich_satellites(dict(c)) for c in chs if isinstance(c, dict)])
    if not m.get("channels"):
        c = build_from_single(m)
        if c: m["channels"] = dedupe_channels([c])
    mcrow = find_mc(m)
    if mcrow and not (m.get("channel") or m.get("channel_ar") or m.get("channels")):
        ch_ar = clean_mc_channel(mcrow.get("channel_ar"))
        if ch_ar:
            c = catalog_for(ch_ar, mcrow.get("channel_alt"))
            ch = {"name": (c.get("name_en") if c else None) or mcrow.get("channel_alt") or ch_ar,
                  "name_ar": ch_ar, "name_en": (c.get("name_en") if c else None) or mcrow.get("channel_alt") or ch_ar,
                  "commentator": mcrow.get("commentator_ar") or m.get("commentator_ar") or m.get("commentator")}
            if c:
                ch["channel_id"] = c.get("channel_id"); ch["kind"] = c.get("kind")
                ch["satellites"] = dedupe_sats([ns for ns in (normalize_sat(s) for s in (c.get("satellites") or [])) if ns])
            m["channel"] = ch["name"]; m["channel_ar"] = ch_ar; m["channel_en"] = ch.get("name_en")
            if not m.get("commentator_ar") and ch.get("commentator"): m["commentator_ar"] = ch["commentator"]
            if not m.get("commentator") and mcrow.get("commentator_ar"): m["commentator"] = mcrow.get("commentator_ar")
            if not m.get("satellites"): m["satellites"] = ch.get("satellites", [])
            m["channels"] = [ch]
    if m.get("channels"):
        first = m["channels"][0]
        if not m.get("channel") and first.get("name"): m["channel"] = first.get("name")
        if not m.get("channel_ar") and first.get("name_ar"): m["channel_ar"] = first.get("name_ar")
        if not m.get("channel_en") and first.get("name_en"): m["channel_en"] = first.get("name_en")
        if not m.get("satellites") and first.get("satellites"): m["satellites"] = first.get("satellites")
        if not m.get("commentator_ar") and first.get("commentator"): m["commentator_ar"] = first.get("commentator")
        if not m.get("commentator") and first.get("commentator"): m["commentator"] = first.get("commentator")

old_by_id = {}
for sec in ("matches","results"):
    for m in old.get(sec, []):
        if m.get("game_id") is not None: old_by_id[str(m.get("game_id"))] = m
RESTORE_KEYS = ("channel","channel_ar","channel_en","platform","platform_ar","channel_source","satellites","satellites_worker","channels","channels_updated_at","commentator","commentator_ar","commentator_ar_source","commentators")
def restore_fields_from(prev, m):
    for k in RESTORE_KEYS:
        v = prev.get(k)
        if v in (None,"",[],{}): continue
        if k in ("channel","channel_ar") and isinstance(v,str) and (" · " in v or v.strip() in ("تطبيق","معلق","قناة")): continue
        if m.get(k) in (None,"",[],{}): m[k] = copy.deepcopy(v)

for doc, secs in ((cur, ("matches","results")), (res, ("matches",)), (up, ("matches",))):
    for sec in secs:
        for m in doc.get(sec, []):
            prev = old_by_id.get(str(m.get("game_id")))
            if prev and not (m.get("channel") or m.get("channels")):
                restore_fields_from(prev, m)
            fill_row(m)

for path, doc in ((DATA/"fixtures.json", cur), (DATA/"results_recent.json", res), (DATA/"fixtures_upcoming.json", up)):
    path.write_text(json.dumps(doc, ensure_ascii=False, indent=1) + "\n", encoding="utf-8")
print("data restored")

ui = ROOT / "app/src/main/java/com/saqoula/tv/ui"
p = ui / "MatchChannelsScreen.kt"
s = p.read_text(encoding="utf-8")
old_block = '''/** قنوات الماتش الحقيقية بس: صفوف التنقّل والأرقام والتواريخ بتتشال قبل العرض. */
internal fun cleanMatchChannels(fixture: Fixture): List<MatchChannel> {
    val direct = fixture.channels.filter { channel ->
        val name = channel.name ?: channel.nameAr ?: channel.nameEn
        !name.isNullOrBlank() &&
            !isBlockedChannelLabel(name) &&
            !isBlockedChannelLabel(channel.nameAr) &&
            !isBlockedChannelLabel(channel.nameEn) &&
            !isBlockedChannelLabel(channel.commentator)
    }
    if (direct.isNotEmpty()) return direct
    val singleLabel = channelArabicLabel(fixture.channel) ?: cleanName(fixture.channelEn)
    if (isBlockedChannelLabel(fixture.channel) || isBlockedChannelLabel(singleLabel)) return emptyList()
    if (singleLabel.isNullOrBlank() && fixture.satellites.isEmpty()) return emptyList()
    return listOf(
        MatchChannel(
            name = fixture.channel ?: singleLabel,
            nameAr = singleLabel,
            nameEn = fixture.channelEn,
            platform = fixture.platformAr ?: fixture.platform,
            commentator = fixture.commentator,
            satellites = fixture.satellites,
        )
    )
}'''
new_block = '''/** قنوات الماتش الحقيقية بس: صفوف التنقّل والأرقام والتواريخ بتتشال قبل العرض. */
internal fun cleanMatchChannels(fixture: Fixture): List<MatchChannel> {
    val direct = fixture.channels.filter { channel ->
        val name = channel.name ?: channel.nameAr ?: channel.nameEn
        !name.isNullOrBlank() &&
            !isBlockedChannelLabel(name) &&
            !isBlockedChannelLabel(channel.nameAr) &&
            !isBlockedChannelLabel(channel.nameEn) &&
            !isBlockedChannelLabel(channel.commentator)
    }
    if (direct.isNotEmpty()) return dedupeMatchChannels(direct)
    val singleLabel = channelArabicLabel(fixture.channel) ?: cleanName(fixture.channelEn)
    if (isBlockedChannelLabel(fixture.channel) || isBlockedChannelLabel(singleLabel)) return emptyList()
    if (singleLabel.isNullOrBlank() && fixture.satellites.isEmpty()) return emptyList()
    return dedupeMatchChannels(
        listOf(
            MatchChannel(
                name = fixture.channel ?: singleLabel,
                nameAr = singleLabel,
                nameEn = fixture.channelEn,
                platform = fixture.platformAr ?: fixture.platform,
                commentator = fixture.commentator,
                satellites = fixture.satellites,
            )
        )
    )
}

/** مفتاح الدمج: الاسم المعروض (عربي/إنجليزي) بعد توحيد الشكل — نفس القناة تبقى سطر واحد. */
private fun channelMergeKey(channel: MatchChannel): String? {
    val candidates = listOfNotNull(
        cleanName(channel.nameAr),
        channelArabicLabel(channel.nameEn),
        channelArabicLabel(channel.name),
        cleanName(channel.nameEn),
        cleanName(channel.name),
    )
    val raw = candidates.firstOrNull { !it.isNullOrBlank() } ?: return null
    return raw.lowercase()
        .replace("beinsports", "bein sports")
        .replace("bein sport ", "bein sports ")
        .replace(Regex("\\\\b(hd|fhd|uhd)\\\\b"), "")
        .replace(Regex("[\\\\s\\\\-_]+"), " ")
        .trim()
        .ifBlank { null }
}

/** دمج القنوات المكررة بنفس الاسم (عربي/إنجليزي) في قناة واحدة مع كل أقمارها. */
internal fun dedupeMatchChannels(items: List<MatchChannel>): List<MatchChannel> {
    val merged = LinkedHashMap<String, MatchChannel>()
    for (channel in items) {
        val key = channelMergeKey(channel) ?: continue
        val existing = merged[key]
        if (existing == null) {
            merged[key] = channel
        } else {
            val satellites = (existing.satellites + channel.satellites)
                .filter { !it.sat.isNullOrBlank() || !it.tp.isNullOrBlank() }
                .distinctBy { "${it.sat.orEmpty()}|${it.tp.orEmpty()}" }
            merged[key] = existing.copy(
                name = existing.name ?: channel.name,
                nameAr = existing.nameAr ?: channel.nameAr,
                nameEn = existing.nameEn ?: channel.nameEn,
                platform = existing.platform ?: channel.platform,
                commentator = existing.commentator ?: channel.commentator,
                kind = existing.kind ?: channel.kind,
                satellites = satellites,
            )
        }
    }
    return merged.values.toList()
}'''
if old_block in s:
    s = s.replace(old_block, new_block)
    p.write_text(s, encoding="utf-8")
    print("MatchChannelsScreen patched")

p = ui / "FixtureDetailsScreen.kt"
s = p.read_text(encoding="utf-8")
old_block = '''/** قناة واحدة في الكارت الجانبي: الاسم + المعلق/المنصة + كل قمر وتردد. */
@Composable
private fun ChannelInfoBlock(channel: MatchChannel) {
    val label = channel.nameAr ?: cleanName(channel.name) ?: cleanName(channel.nameEn)
    Column(
        modifier = Modifier.fillMaxWidth().padding(vertical = 2.dp),
        verticalArrangement = Arrangement.spacedBy(1.dp),
    ) {
        if (!label.isNullOrBlank()) {
            ShrinkText(
                text = refLtr(label),
                color = SoftWhite,
                maxFontSize = MetaSize,
                fontWeight = FontWeight.Bold,
                modifier = Modifier.fillMaxWidth(),
            )
        }
        val detail = cleanName(channel.commentator)?.let { "المعلق: $it" }
            ?: cleanName(channel.platform)
        if (!detail.isNullOrBlank()) {
            ShrinkText(
                text = refLtr(detail),
                color = SoftWhite,
                maxFontSize = 11.sp,
                modifier = Modifier.fillMaxWidth(),
            )
        }
        channel.satellites.forEach { satellite ->
            val line = listOfNotNull(satellite.sat, satellite.tp)
                .filter { it.isNotBlank() }
                .joinToString(" · ")
            if (line.isNotBlank()) {
                ShrinkText(
                    text = refLtr(line),
                    color = Muted,
                    maxFontSize = 11.sp,
                    minFontSize = 8.sp,
                    modifier = Modifier.fillMaxWidth(),
                )
            }
        }
    }
}'''
new_block = '''/** قناة واحدة في الكارت الجانبي: سطر واحد بالاسم + المعلق/المنصة — الأقمار والتردد في شاشة القنوات. */
@Composable
private fun ChannelInfoBlock(channel: MatchChannel) {
    val label = channelArabicLabel(channel.name) ?: cleanName(channel.nameAr) ?: cleanName(channel.nameEn)
        ?: cleanName(channel.name)
    val detail = cleanName(channel.commentator)?.let { "المعلق: $it" }
        ?: cleanName(channel.platform)
    val line = listOfNotNull(label, detail).filter { it.isNotBlank() }.joinToString(" · ")
    if (line.isNotBlank()) {
        ShrinkText(
            text = refLtr(line),
            color = SoftWhite,
            maxFontSize = MetaSize,
            fontWeight = FontWeight.Bold,
            modifier = Modifier.fillMaxWidth().padding(vertical = 2.dp),
        )
    }
}'''
if old_block in s:
    s = s.replace(old_block, new_block)
    p.write_text(s, encoding="utf-8")
    print("FixtureDetailsScreen patched")

g = (ROOT / "app/build.gradle.kts").read_text(encoding="utf-8")
mcode = re.search(r"versionCode\s*=\s*(\d+)", g)
mname = re.search(r'versionName\s*=\s*"(\d+)\.(\d+)\.(\d+)"', g)
if mcode and mname:
    g = g.replace(mcode.group(0), f"versionCode = {int(mcode.group(1))+1}")
    newname = f"{mname.group(1)}.{mname.group(2)}.{int(mname.group(3))+1}"
    g = g.replace(mname.group(0), f'versionName = "{newname}"')
    (ROOT / "app/build.gradle.kts").write_text(g, encoding="utf-8")
    print("version", newname, int(mcode.group(1))+1)

sc = ROOT / "scripts"
p = sc / "preserve_fields.py"
s = p.read_text(encoding="utf-8")
s = s.replace('def merge_by_game_id(entries, previous_path):\n    try: doc = json.loads(Path(previous_path).read_text(encoding="utf-8"))\n    except (OSError, ValueError): return 0\n    rows = doc.get("matches") if isinstance(doc, dict) else None',
              'def merge_by_game_id(entries, previous_path, section="matches"):\n    try: doc = json.loads(Path(previous_path).read_text(encoding="utf-8"))\n    except (OSError, ValueError): return 0\n    rows = doc.get(section) if isinstance(doc, dict) else None')
p.write_text(s, encoding="utf-8")

p = sc / "collect_results_upcoming.py"
s = p.read_text(encoding="utf-8")
s = s.replace('''    payload = {
        "updated_at": now.isoformat(),
        "window_days": PAST_DAYS,''', '''    preserved = merge_by_game_id(entries, RESULTS_PATH)
    payload = {
        "updated_at": now.isoformat(),
        "window_days": PAST_DAYS,''', 1)
s = s.replace('''    write_json(RESULTS_PATH, payload)

    def counted(field: str) -> int:
        return sum(1 for entry in entries if entry.get(field))''', '''    write_json(RESULTS_PATH, payload)
    if preserved:
        print(f"results: محفوظ {preserved} حقل (قنوات/أقمار/معلق/حكم)")

    def counted(field: str) -> int:
        return sum(1 for entry in entries if entry.get(field))''', 1)
s = s.replace('''    fixtures = load_json(FIXTURES_PATH, None)
    if isinstance(fixtures, dict):
        fixtures["results"] = [slim_result(entry) for entry in result_matches]
        fixtures["results_count"] = len(result_matches)''', '''    fixtures = load_json(FIXTURES_PATH, None)
    if isinstance(fixtures, dict):
        slim = [slim_result(entry) for entry in result_matches]
        merge_by_game_id(slim, FIXTURES_PATH, section="results")
        fixtures["results"] = slim
        fixtures["results_count"] = len(result_matches)''', 1)
p.write_text(s, encoding="utf-8")

p = sc / "collect_espn.py"
s = p.read_text(encoding="utf-8")
s = s.replace('from collect_matches import DATA_DIR, now_cairo, parse_iso, write_json  # noqa: E402\nfrom team_match import find_match  # noqa: E402',
              'from collect_matches import DATA_DIR, now_cairo, parse_iso, write_json  # noqa: E402\nfrom preserve_fields import merge_by_game_id  # noqa: E402\nfrom team_match import find_match  # noqa: E402', 1)
s = s.replace('''    if applied:
        write_json(FIXTURES_PATH, fixtures)''', '''    if applied:
        preserved = merge_by_game_id(entries, FIXTURES_PATH)
        write_json(FIXTURES_PATH, fixtures)
        if preserved:
            print(f"fixtures.json: محفوظ {preserved} حقل من النسخة السابقة")''', 1)
p.write_text(s, encoding="utf-8")

p = sc / "sportmonks.py"
s = p.read_text(encoding="utf-8")
s = s.replace('sys.path.insert(0, str(pathlib.Path(__file__).resolve().parent))\nfrom sportmonks_api import *  # noqa: E402,F401,F403',
              'sys.path.insert(0, str(pathlib.Path(__file__).resolve().parent))\nfrom preserve_fields import merge_by_game_id  # noqa: E402\nfrom sportmonks_api import *  # noqa: E402,F401,F403', 1)
s = s.replace('''    if write_json_like(path, doc, original):
        stats["files_written"].append(path.name)''', '''    for key, rows in targets:
        preserved = merge_by_game_id(rows, path, section=key)
        if preserved:
            stats["fields_preserved"] = stats.get("fields_preserved", 0) + preserved
    if write_json_like(path, doc, original):
        stats["files_written"].append(path.name)''', 1)
p.write_text(s, encoding="utf-8")

p = sc / "open_datasets_merge.py"
s = p.read_text(encoding="utf-8")
s = s.replace('from datetime import datetime, timedelta, timezone', '''from datetime import datetime, timedelta, timezone

import sys as _sys
_sys.path.insert(0, os.path.dirname(os.path.abspath(__file__)))
from preserve_fields import merge_by_game_id  # noqa: E402''', 1)
s = s.replace('''    def flush(self):
        if self.changed & {"fixtures", "results"}:
            self.fx["updated_at"] = isoc(NOW)''', '''    def flush(self):
        if self.changed & {"fixtures", "results"}:
            fx_path = os.path.join(DATA, "fixtures.json")
            merge_by_game_id(self.fx.get("matches") or [], fx_path, section="matches")
            merge_by_game_id(self.fx.get("results") or [], fx_path, section="results")
            merge_by_game_id(self.rs.get("matches") or [], os.path.join(DATA, "results_recent.json"), section="matches")
            merge_by_game_id(self.up.get("matches") or [], os.path.join(DATA, "fixtures_upcoming.json"), section="matches")
            self.fx["updated_at"] = isoc(NOW)''', 1)
p.write_text(s, encoding="utf-8")
print("scripts patched")
