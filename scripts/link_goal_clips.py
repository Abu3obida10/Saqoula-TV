#!/usr/bin/env python3
"""Link Telegram goal clips to match fixtures (teams + date + minute) and add match summaries."""
import json, re, difflib, collections, os, datetime

D = os.path.join(os.path.dirname(os.path.dirname(os.path.abspath(__file__))), "docs", "data")

def load(n):
    with open(os.path.join(D, n), encoding="utf-8") as f:
        return json.load(f)

def save(n, obj):
    with open(os.path.join(D, n), "w", encoding="utf-8") as f:
        json.dump(obj, f, ensure_ascii=False, indent=1)

def norm(s):
    if not s:
        return ""
    for a, b in [("أ", "ا"), ("إ", "ا"), ("آ", "ا"), ("ى", "ي"), ("ة", "ه"), ("ـ", ""), ("ليفربول", "يفربول"), ("ضن داونز", "صن داونز"), ("ضن", "صن")]:
        s = s.replace(a, b)
    s = re.sub(r"[^\w\u0600-\u06FF ]", " ", s)
    toks = [t[2:] if t.startswith("ال") and len(t) > 3 else t for t in s.split()]
    return " ".join(toks)

def sim(a, b):
    a, b = norm(a), norm(b)
    if not a or not b:
        return 0
    if a == b:
        return 1
    if a in b or b in a:
        return 0.92
    return difflib.SequenceMatcher(None, a, b).ratio()

def day_idx(d):
    return int(d[:4]) * 372 + int(d[5:7]) * 31 + int(d[8:10])

def summary_text(m):
    h = m.get("home_ar") or m.get("home")
    a = m.get("away_ar") or m.get("away")
    hs, as_ = m.get("home_score"), m.get("away_score")
    if hs is None or as_ is None:
        return None
    if hs > as_:
        res = f"فاز {h} على {a} {hs}-{as_}"
    elif as_ > hs:
        res = f"فاز {a} على {h} {as_}-{hs}"
    else:
        res = f"تعادل {h} مع {a} {hs}-{as_}"
    gs = []
    for g in (m.get("goals") or []):
        if not isinstance(g, dict):
            continue
        mn, pl = g.get("minute"), (g.get("player") or g.get("player_ar"))
        if mn is None or not pl or mn > 120:
            continue
        tm = (h if g.get("team") == "home" else a) if g.get("team") in ("home", "away") else ""
        gs.append(f"{pl} ({mn}'{' ض.ج' if g.get('penalty') else ''}) {tm}".strip())
    if gs:
        res += " — الأهداف: " + "، ".join(gs[:8]) + ("…" if len(gs) > 8 else "")
    return res

def main():
    gc = load("goal_clips.json")
    fx = load("fixtures.json")
    rr = load("results_recent.json")
    clips = gc.get("items", [])
    allm = {}
    for m in fx.get("matches", []) + fx.get("results", []) + rr.get("matches", []):
        if m.get("game_id") is not None:
            allm[m["game_id"]] = m
    def find_match(c):
        best = None
        for mid, m in allm.items():
            h = m.get("home_ar") or m.get("home")
            a = m.get("away_ar") or m.get("away")
            s = max(min(sim(c.get("home_ar"), h), sim(c.get("away_ar"), a)),
                    min(sim(c.get("home_ar"), a), sim(c.get("away_ar"), h)))
            if s < 0.75:
                continue
            d = (m.get("kickoff") or "")[:10]
            if d and abs(day_idx(d) - day_idx(c.get("date", "2026-01-01"))) > 1:
                continue
            bonus = 0
            for g in (m.get("goals") or []):
                if isinstance(g, dict) and abs((g.get("minute") or 0) - (c.get("minute") or 0)) <= 2:
                    bonus = 0.03
                    break
            score = min(1.0, s + bonus)
            if best is None or score > best[0]:
                best = (score, mid, m)
        return best
    by = collections.defaultdict(list)
    linked = 0
    for c in clips:
        b = find_match(c)
        if b:
            score, mid, m = b
            c["match_id"] = mid
            c["match_key"] = f"365-{mid}"
            c["match_in_fixtures"] = True
            c["match_confidence"] = round(score, 2)
            c["confidence"] = round(score, 2)
            c["match_home_ar"] = m.get("home_ar")
            c["match_away_ar"] = m.get("away_ar")
            c["match_kickoff"] = m.get("kickoff")
            linked += 1
        else:
            c["match_key"] = c.get("match_id") or f"tg-{c.get('merge_base','x')}"
            c["match_in_fixtures"] = False
            c["match_confidence"] = 0.0
            c["confidence"] = 0.0
        by[str(c.get("match_key"))].append(c["id"])
    gc["items"] = clips
    gc["count"] = len(clips)
    gc["linked_count"] = linked
    gc["unlinked_count"] = len(clips) - linked
    gc["updated_at"] = datetime.datetime.now(datetime.timezone(datetime.timedelta(hours=2))).isoformat(timespec="seconds")
    for c in clips:
        if not c.get("telegram_link"):
            c["telegram_link"] = c.get("post_url")
        srcs = []
        for u in [c.get("post_url")] + list(c.get("alt_posts") or []) + list(c.get("sources") or []):
            if u and u not in srcs:
                srcs.append(u)
        c["sources"] = srcs[:12]
        c["sources_count"] = len(c["sources"])
        if not c.get("fingerprint"):
            c["fingerprint"] = c.get("id")
    gc["linked_count"] = linked
    gc["unlinked_count"] = len(clips) - linked
    gc["count"] = len(clips)
    save("goal_clips.json", gc)
    idmap = {c["id"]: c for c in clips}
    save("goal_clips_by_match.json", {"updated_at": gc["updated_at"], "matches_count": len(by), "clips_count": len(clips), "by_match": {k: [idmap[i] for i in v] for k, v in by.items()}})
    sm = 0
    texts = {}
    for m in rr.get("matches", []):
        if m.get("status") != "finished":
            continue
        t = summary_text(m)
        if t:
            m["summary_text"] = t
            texts[m.get("game_id")] = t
            sm += 1
    save("results_recent.json", rr)
    for m in fx.get("results", []):
        if m.get("game_id") in texts:
            m["summary_text"] = texts[m.get("game_id")]
    save("fixtures.json", fx)
    print(f"linked={linked} unlinked={len(clips)-linked} matches={len(by)} summaries={sm}")

if __name__ == "__main__":
    main()
# trigger
