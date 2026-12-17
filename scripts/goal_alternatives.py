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


def norm(s):
    if not s:
        return ""
    s = str(s)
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
    direct = sim(s, h) >= 0.78 and sim(o, a) >= 0.78
    swapped = sim(s, a) >= 0.78 and sim(o, h) >= 0.78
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

    for c in items:
        sources = build_sources(c, posts, web_items)
        c["sources"] = sources
        c["alternatives"] = sources[1:] if len(sources) > 1 else []
        c["sources_count"] = len(sources)
        c["alt_posts"] = [s["url"] for s in sources if s["type"] == "telegram"]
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
        "posts_pool": len(posts),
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
