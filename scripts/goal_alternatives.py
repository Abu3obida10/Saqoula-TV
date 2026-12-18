#!/usr/bin/env python3
"""Build a full, ordered sources[] list for every goal clip and merge it into
docs/data/goal_clips.json and docs/data/goal_clips_by_match.json.

Sources per goal:
- the primary/local media (docs/assets/... -> raw URL) and CDN link
- every matching Telegram post from all channels (same teams + minute + player),
  from both goals_telegram.json and telegram_userbot_goals.json
- web sources (X / YouTube shorts / sports sites) from goals_x.json and any
  goals_web.json if present
- telegram_link / post_url as final fallback

Each source: {"type", "url", "label", "host"}.
"""
import collections
import datetime
import difflib
import json
import os
import re

ROOT = os.path.dirname(os.path.dirname(os.path.abspath(__file__)))
D = os.path.join(ROOT, "docs", "data")
RAW_BASE = "https://raw.githubusercontent.com/Abu3obida10/Saqoula-TV/main/"

CHANNEL_LABELS = {
    "Koortk_Goals": "Koortk Goals",
    "FASTERGOALEGYY": "Faster Goal Egy",
    "fastergoal30": "Faster Goal 30",
    "OffsideOffside1": "Media Offside",
    "Offsideahdaff": "Offside Ahdaff",
    "MEDIAYSMSPORTS1": "Media YSM Sports",
    "YSMSPRZ72": "YSM Sports",
    "worldsport2": "World Sport",
    "mercato077": "Mercato",
    "magicoo3": "Magico",
    "fajersport": "Fajer Sport",
    "eplzgoals": "EPL Goals",
    "TheGoalsZone": "The Goals Zone",
}


def load(name, default=None):
    path = os.path.join(D, name)
    if not os.path.exists(path):
        return default
    try:
        with open(path, encoding="utf-8") as f:
            return json.load(f)
    except Exception:
        return default


def save(name, obj):
    path = os.path.join(D, name)
    with open(path, "w", encoding="utf-8") as f:
        json.dump(obj, f, ensure_ascii=False, indent=1)


def fix_mojibake(value):
    if not isinstance(value, str) or not value:
        return value
    if any(ch in value for ch in ("Ø", "Ù", "â", "Ã")):
        try:
            fixed = value.encode("latin1").decode("utf-8")
            if fixed and fixed != value:
                return fixed
        except Exception:
            pass
    return value


TEAM_DISPLAY = {
    "سرفينا زفيردا": "سرفينا زفيردا",
    "باناثينايكوس": "باناثينايكوس",
    "برايتون": "برايتون",
}


def team_norm(s):
    n = norm(s)
    if not n:
        return ""
    if "زفيردا" in n or "نجم احمر" in n or "ريد ستار" in n or "رد ستار" in n or "ستار بلغراد" in n:
        return "سرفينا زفيردا"
    if "باناثين" in n:
        return "باناثينايكوس"
    if "برايتون" in n:
        return "برايتون"
    return n


def team_display(s):
    raw = fix_mojibake(str(s or "")).strip()
    n = team_norm(raw)
    return TEAM_DISPLAY.get(n, raw)


def norm(s):
    if not s:
        return ""
    s = fix_mojibake(str(s))
    for a, b in [
        ("\u0623", "\u0627"), ("\u0625", "\u0627"), ("\u0622", "\u0627"), ("\u0649", "\u064a"), ("\u0629", "\u0647"), ("\u0640", ""),
        ("\u0644\u064a\u0641\u0631\u0628\u0648\u0644", "\u064a\u0641\u0631\u0628\u0648\u0644"), ("\u0636\u0646 \u062f\u0627\u0648\u0646\u0632", "\u0635\u0646 \u062f\u0627\u0648\u0646\u0632"), ("\u0636\u0646", "\u0635\u0646"),
    ]:
        s = s.replace(a, b)
    s = re.sub(r"[^\w\u0600-\u06FF ]", " ", s)
    toks = [t[2:] if t.startswith("\u0627\u0644") and len(t) > 3 else t for t in s.split()]
    return " ".join(toks)


def sim(a, b):
    a, b = norm(a), norm(b)
    if not a or not b:
        return 0.0
    if a == b:
        return 1.0
    if a in b or b in a:
        return 0.92
    return difflib.SequenceMatcher(None, a, b).ratio()


def team_sim(a, b):
    a, b = team_norm(a), team_norm(b)
    if not a or not b:
        return 0.0
    if a == b:
        return 1.0
    if a in b or b in a:
        return 0.92
    return difflib.SequenceMatcher(None, a, b).ratio()


def player_sim(a, b):
    a, b = norm(a), norm(b)
    if not a or not b:
        return 0.0
    if a == b or a in b or b in a:
        return 0.95
    ta, tb = a.split(), b.split()
    if ta and tb:
        last = max(max((sim(x, y) for x in ta for y in tb), default=0.0), 0.0)
        if last >= 0.86:
            return last
    return difflib.SequenceMatcher(None, a, b).ratio()


def pretty_channel(ch):
    if not ch:
        return ""
    ch = str(ch).strip()
    return CHANNEL_LABELS.get(ch, ch.replace("_", " ").strip())


def absolute_url(raw):
    if not raw:
        return ""
    url = str(raw).strip()
    if not url:
        return ""
    if url.startswith("http://") or url.startswith("https://"):
        return url
    if url.startswith("docs/") or url.startswith("assets/"):
        return RAW_BASE + url.lstrip("/")
    if url.startswith("t.me/") or url.startswith("telegram.me/"):
        return "https://" + url
    if url.startswith("//"):
        return "https:" + url
    return url


def host_of(url):
    m = re.match(r"https?://([^/]+)", url or "", re.I)
    if not m:
        return ""
    return m.group(1).lower()


def guess_type(url, hint=""):
    low = (url or "").lower()
    hint = (hint or "").lower()
    if hint in ("local", "cdn", "telegram", "youtube", "x", "web", "video"):
        return hint
    if "t.me/" in low or "telegram.me/" in low:
        return "telegram"
    if "youtube.com" in low or "youtu.be" in low:
        return "youtube"
    if "x.com/" in low or "twitter.com/" in low:
        return "x"
    if low.startswith(RAW_BASE.lower() + "docs/assets/"):
        return "local"
    if ".mp4" in low or ".m3u8" in low or ".webm" in low:
        return "cdn" if "raw.githubusercontent" not in low else "local"
    return "web"


def same_teams(clip, post):
    h = clip.get("home_ar") or ""
    a = clip.get("away_ar") or ""
    s = post.get("scoring_team") or post.get("team") or post.get("home_ar") or ""
    o = post.get("opponent") or post.get("away_ar") or ""
    if not h or not a or not s or not o:
        return False
    direct = team_sim(s, h) >= 0.78 and team_sim(o, a) >= 0.78
    swapped = team_sim(s, a) >= 0.78 and team_sim(o, h) >= 0.78
    return direct or swapped


def post_matches(clip, post):
    if not same_teams(clip, post):
        return False
    cm, pm = clip.get("minute"), post.get("minute")
    if cm is not None and pm is not None:
        try:
            if abs(int(cm) - int(pm)) > 1:
                return False
        except Exception:
            pass
    cs = clip.get("player_ar")
    ps = post.get("player_ar")
    if cs and ps:
        if player_sim(cs, ps) < 0.68:
            return False
    return True


def clip_quality(c):
    return (
        1 if c.get("match_in_fixtures") or c.get("match_home_ar") else 0,
        1 if c.get("media_local") else 0,
        1 if (c.get("media_cdn") or c.get("media_url")) else 0,
        len(c.get("channels") or []),
        len(c.get("sources") or []),
        1 if c.get("assist_ar") else 0,
        1 if c.get("player_ar") else 0,
        1 if c.get("score_home") is not None else 0,
    )


def same_goal_clip(a, b):
    h1, a1 = a.get("home_ar") or "", a.get("away_ar") or ""
    h2, a2 = b.get("home_ar") or "", b.get("away_ar") or ""
    if not (h1 and a1 and h2 and a2):
        return False
    direct = team_sim(h1, h2) >= 0.78 and team_sim(a1, a2) >= 0.78
    swapped = team_sim(h1, a2) >= 0.78 and team_sim(a1, h2) >= 0.78
    if not (direct or swapped):
        return False
    m1, m2 = a.get("minute"), b.get("minute")
    if m1 is not None and m2 is not None:
        try:
            if abs(int(m1) - int(m2)) > 1:
                return False
        except Exception:
            pass
    p1, p2 = a.get("player_ar"), b.get("player_ar")
    if p1 and p2 and player_sim(p1, p2) < 0.68:
        return False
    if p1 and p2:
        return True
    s1 = (a.get("score_home"), a.get("score_away"))
    s2 = (b.get("score_home"), b.get("score_away"))
    if s1 != (None, None) and s2 != (None, None):
        if swapped:
            s2 = (s2[1], s2[0])
        if s1 != s2:
            return False
    return True


def merge_clip_pair(primary, other):
    channels = list(primary.get("channels") or [primary.get("channel")] or [])
    for ch in list(other.get("channels") or [other.get("channel")] or []):
        if ch and ch not in channels:
            channels.append(ch)
    primary["channels"] = channels
    merged_links = []
    for raw in list(primary.get("sources") or []) + list(primary.get("alt_posts") or []) + list(other.get("sources") or []) + list(other.get("alt_posts") or []):
        url = raw.get("url") if isinstance(raw, dict) else raw
        if url and url not in merged_links:
            merged_links.append(url)
    primary["alt_posts"] = merged_links
    for field in ("assist_ar", "player_ar", "score_home", "score_away", "goal_no", "published_at", "date",
                  "match_id", "match_key", "match_home_ar", "match_away_ar", "match_kickoff",
                  "media_cdn", "thumb", "thumb_local", "raw_text"):
        if primary.get(field) in (None, "", [], {}) and other.get(field) not in (None, "", [], {}):
            primary[field] = other.get(field)
    if other.get("match_in_fixtures") and not primary.get("match_in_fixtures"):
        primary["match_in_fixtures"] = True
        for field in ("match_id", "match_key", "match_home_ar", "match_away_ar", "match_kickoff", "match_confidence"):
            if other.get(field) not in (None, "", []):
                primary[field] = other.get(field)
    return primary


def dedupe_clips(items):
    ordered = sorted(items, key=clip_quality, reverse=True)
    clusters = []
    merged = 0
    for clip in ordered:
        clip["home_ar"] = team_display(clip.get("home_ar"))
        clip["away_ar"] = team_display(clip.get("away_ar"))
        hit = None
        for primary in clusters:
            if same_goal_clip(primary, clip):
                hit = primary
                break
        if hit is None:
            clusters.append(clip)
        else:
            merge_clip_pair(hit, clip)
            merged += 1
    for clip in clusters:
        if clip.get("match_home_ar") and clip.get("match_away_ar"):
            clip["home_ar"] = clip["match_home_ar"]
            clip["away_ar"] = clip["match_away_ar"]
        clip["home_ar"] = team_display(clip.get("home_ar"))
        clip["away_ar"] = team_display(clip.get("away_ar"))
        clip["merge_base"] = f"{team_norm(clip.get('home_ar'))}|{team_norm(clip.get('away_ar'))}|{clip.get('minute_label')}"
    clusters.sort(key=lambda c: c.get("published_at") or "", reverse=True)
    return clusters, merged


def build_sources(clip, posts, web_items):
    out = []
    seen = set()

    def add(kind, raw_url, label="", host=""):
        url = absolute_url(raw_url)
        if not url:
            return
        key = url.split("#")[0].rstrip("/").lower()
        if key in seen:
            return
        seen.add(key)
        out.append({
            "type": kind,
            "url": url,
            "label": label or (host or host_of(url) or ""),
            "host": host or host_of(url),
        })

    ch = clip.get("channel") or ""
    ch_label = pretty_channel(ch)

    # 1) local media file (repo raw) — fastest and never a dead CDN.
    local = clip.get("media_local") or ""
    if not local and str(clip.get("media_url") or "").startswith(("docs/", "assets/")):
        local = clip.get("media_url")
    if local:
        add("local", local, ch_label or "\u0641\u064a\u062f\u064a\u0648 \u0627\u0644\u062a\u0637\u0628\u064a\u0642")

    # 2) media_url / media_cdn (converted to absolute URL).
    media_url = str(clip.get("media_url") or "").strip()
    if media_url and not media_url.startswith(("docs/", "assets/")):
        add(guess_type(media_url, "cdn"), media_url, ch_label or host_of(media_url))
    cdn = str(clip.get("media_cdn") or "").strip()
    if cdn:
        add("cdn", cdn, ch_label or host_of(cdn))

    # 3) telegram posts from every channel (same teams + minute + player).
    matched = sorted(
        (p for p in posts if post_matches(clip, p)),
        key=lambda p: (0 if p.get("channel") == ch else 1, p.get("published_at") or ""),
    )
    for post in matched:
        url = post.get("post_url") or post.get("url")
        if url:
            add("telegram", url, pretty_channel(post.get("channel") or "") or "\u062a\u0644\u064a\u062c\u0631\u0627\u0645", "t.me")

    # 4) web sources (X / YouTube / sports sites) if present.
    for post in web_items:
        if post_matches(clip, post):
            url = post.get("url") or post.get("video_url") or post.get("link") or post.get("media_url")
            if url:
                add(guess_type(url), url, pretty_channel(post.get("channel") or post.get("source") or "") or host_of(absolute_url(url)))

    # 5) existing source / alt links (may include telegram or web links not in the files above).
    for raw in list(clip.get("sources") or []) + list(clip.get("alt_posts") or []):
        if isinstance(raw, dict):
            url = raw.get("url") or ""
            label = raw.get("label") or ""
            hint = raw.get("type") or ""
        else:
            url = str(raw or "")
            label = ""
            hint = ""
        if url:
            add(guess_type(absolute_url(url), hint), url, label or ch_label or host_of(absolute_url(url)))

    # 6) telegram_link / post_url as the last fallback.
    for raw in (clip.get("telegram_link"), clip.get("post_url")):
        if raw:
            add("telegram", raw, ch_label or "\u062a\u0644\u064a\u062c\u0631\u0627\u0645", "t.me")

    return out


def run():
    gc = load("goal_clips.json", {}) or {}
    items = gc.get("items") or []
    clips_before_dedupe = len(items)
    items, duplicates_merged = dedupe_clips(items)
    gt = load("goals_telegram.json", {}) or {}
    ut = load("telegram_userbot_goals.json", {}) or {}
    gx = load("goals_x.json", [])
    gw = load("goals_web.json", [])

    posts = []
    seen_posts = set()
    for src_name, data in (("public", gt), ("userbot", ut)):
        arr = data.get("items") if isinstance(data, dict) else (data or [])
        for p in arr or []:
            if not isinstance(p, dict):
                continue
            url = p.get("post_url") or p.get("url")
            if not url:
                continue
            key = absolute_url(url).rstrip("/").lower()
            if key in seen_posts:
                continue
            seen_posts.add(key)
            q = dict(p)
            for field in ("raw_text", "player_ar", "assist_ar", "scoring_team", "opponent", "home_ar", "away_ar"):
                if isinstance(q.get(field), str):
                    q[field] = fix_mojibake(q[field])
            q["_via"] = src_name
            posts.append(q)

    def listify(data):
        if isinstance(data, dict):
            return data.get("items") or []
        return data or []

    web_items = [p for p in listify(gx) + listify(gw) if isinstance(p, dict)]

    total_sources = 0
    multi = 0
    direct_video = 0
    telegram_only = 0
    cdn_goals = 0
    cdn_with_alt = 0
    local_goals = 0
    fallback_goals = 0
    multi_telegram = 0
    single_telegram = 0
    media_offside_goals = 0
    media_offside_multi = 0
    channels_with_goals = collections.Counter()

    for c in items:
        sources = build_sources(c, posts, web_items)
        c["sources"] = sources
        c["alternatives"] = sources[1:] if len(sources) > 1 else []
        c["sources_count"] = len(sources)
        c["alt_posts"] = [s["url"] for s in sources if s["type"] == "telegram"]
        tg_posts = [s for s in sources if s["type"] == "telegram"]
        if len(tg_posts) > 1:
            multi_telegram += 1
        elif len(tg_posts) == 1:
            single_telegram += 1
        for ch in (c.get("channels") or [c.get("channel")]):
            if ch:
                channels_with_goals[ch] += 1
        if "OffsideOffside1" in (c.get("channels") or [c.get("channel")]):
            media_offside_goals += 1
            if len(tg_posts) > 1:
                media_offside_multi += 1
        if not c.get("telegram_link"):
            c["telegram_link"] = c.get("post_url") or next((s["url"] for s in sources if s["type"] == "telegram"), None)
        mu = str(c.get("media_url") or "").strip()
        if mu.startswith(("docs/", "assets/")):
            c["media_url"] = absolute_url(mu)
        elif not mu and c.get("media_local"):
            c["media_url"] = absolute_url(c["media_local"])
        if not c.get("media_url") and sources:
            # keep the goal playable in every screen even if it only has Telegram/web sources
            c["media_url"] = sources[0]["url"]

        types = {s["type"] for s in sources}
        n = len(sources)
        total_sources += n
        if n > 1:
            multi += 1
        if types & {"local", "cdn", "video"}:
            direct_video += 1
        if types == {"telegram"}:
            telegram_only += 1
        if "local" in types:
            local_goals += 1
        if "cdn" in types:
            cdn_goals += 1
            if any(s["type"] in ("telegram", "local", "video") for s in sources):
                cdn_with_alt += 1
        if str(c.get("media_status") or "") in ("cdn_only", "userbot_too_big", "cdn_error"):
            fallback_goals += 1

    now = datetime.datetime.now(datetime.timezone(datetime.timedelta(hours=2))).isoformat(timespec="seconds")
    gc["items"] = items
    gc["count"] = len(items)
    gc["updated_at"] = now
    save("goal_clips.json", gc)

    by = collections.OrderedDict()
    for c in items:
        key = str(c.get("match_key") or c.get("match_id") or "unknown")
        by.setdefault(key, []).append(c)
    save("goal_clips_by_match.json", {
        "updated_at": now,
        "matches_count": len(by),
        "clips_count": len(items),
        "by_match": by,
    })

    avg = round(total_sources / len(items), 2) if items else 0
    stats = {
        "updated_at": now,
        "goals": len(items),
        "duplicates_merged": duplicates_merged,
        "clips_before_dedupe": clips_before_dedupe,
        "posts_pool": len(posts),
        "goals_with_multiple_telegram_posts": multi_telegram,
        "goals_with_one_telegram_post": single_telegram,
        "media_offside_goals": media_offside_goals,
        "media_offside_goals_with_alternative": media_offside_multi,
        "channels_with_goals": dict(channels_with_goals.most_common()),
        "web_pool": len(web_items),
        "sources_total": total_sources,
        "goals_with_more_than_one_source": multi,
        "average_sources_per_goal": avg,
        "goals_with_direct_video": direct_video,
        "goals_with_local_video": local_goals,
        "telegram_only_goals": telegram_only,
        "goals_with_cdn": cdn_goals,
        "cdn_goals_with_alternative": cdn_with_alt,
        "goals_needing_fallback": fallback_goals,
        "source_types": dict(collections.Counter(s["type"] for c in items for s in c["sources"])),
        "max_sources": max((len(c["sources"]) for c in items), default=0),
    }
    save("goal_alternatives_report.json", stats)
    print(json.dumps(stats, ensure_ascii=False))
    return stats


if __name__ == "__main__":
    run()
