import pathlib

p = pathlib.Path("scripts/collect_telegram.py")
s = p.read_text(encoding="utf-8")

# 1) SEED_CHANNELS additions
anchor = '    {"handle": "PSG_Arabic_3", "kind": "news"},\n]'
assert anchor in s, "seed anchor missing"
new_channels = [
    ("worldsport2", "goals"),
    ("vid0goal", "goals"),
    ("YSMSPRZ", "goals"),
    ("soccer_gooal", "goals"),
    ("efoot_vids", "goals"),
    ("fajersport", "goals"),
    ("mo_gool", "goals"),
    ("mulakhasatkora", "goals"),
    ("alfatihie", "goals"),
    ("koora4news", "goals"),
    ("eplzgoals", "goals"),
    ("TheGoalsZone", "goals"),
    ("thepremiersleague", "goals"),
    ("worldcupsgoalz", "goals"),
]
add = "".join(f'    {{"handle": "{h}", "kind": "{k}"}},\n' for h, k in new_channels)
s = s.replace(anchor, '    {"handle": "PSG_Arabic_3", "kind": "news"},\n' + add + ']', 1)

# 2) regex additions
old_teams = '''SCORE_RE = re.compile(r"\\[\\s*(\\d{1,2})\\s*[-–—:]\\s*(\\d{1,2})\\s*\\]")'''
assert old_teams in s, "score regex missing"
new_teams = old_teams + '''
# «هدف أول ريال مدريد في مرمى أرسنال» — صياغة قنوات تانية (الرياضة عالمنا الأول)
TEAMS_IN_MARMA_RE = re.compile(
    r"هدف\\s+(?:[\\u0621-\\u064A\\u064B-\\u0652]+\\s+)?(?P<one>[^.\\n\\[\\(]{2,40}?)\\s+في\\s+مرمى\\s+"
    r"(?P<two>[^.\\n\\[\\(]{2,40}?)\\s*(?=[.\\[(\\n]|$)"
)'''
s = s.replace(old_teams, new_teams, 1)

old_ord = 'ORDINAL_RE = re.compile(r"هدف\\s+([\\u0621-\\u064A\\u064B-\\u0652]+)\\s*ل")'
assert old_ord in s, "ordinal regex missing"
s = s.replace(old_ord, 'ORDINAL_RE = re.compile(r"هدف\\s+([\\u0621-\\u064A\\u064B-\\u0652]+)")', 1)

old_assist = 'ASSIST_RE = re.compile(r"🎯\\ufe0f?\\s*([^.\\n\\[\\(]+)")'
assert old_assist in s, "assist regex missing"
s = s.replace(old_assist, 'ASSIST_RE = re.compile(r"(?:🎯|🅰)\\ufe0f?\\s*([^.\\n\\[\\(]+)")', 1)

# 3) parse_goal update
old_parse = '''    minute = MINUTE_RE.search(text)
    teams = TEAMS_RE.search(text)
    score = SCORE_RE.search(text)
    if not (minute and teams):
        return None
    ordinal = ORDINAL_RE.search(text)
    goal_no = None
    if ordinal:
        goal_no = ORDINALS.get(norm_ar(ordinal.group(1)))
    player = PLAYER_RE.search(text)
    assist = ASSIST_RE.search(text)
    home = re.sub(r"^ل\\s*ـ?\\s*", "", teams.group("one").strip(" .،:|-"))
    away = re.sub(r"^ل\\s*ـ?\\s*", "", teams.group("two").strip(" .،:|-"))'''
assert old_parse in s, "parse block missing"
new_parse = '''    minute = MINUTE_RE.search(text)
    teams = TEAMS_RE.search(text)
    in_marma = None if teams else TEAMS_IN_MARMA_RE.search(text)
    score = SCORE_RE.search(text)
    if not (minute and (teams or in_marma)):
        return None
    picked = teams or in_marma
    ordinal = ORDINAL_RE.search(text)
    goal_no = None
    if ordinal:
        goal_no = ORDINALS.get(norm_ar(ordinal.group(1)))
    player = PLAYER_RE.search(text)
    assist = ASSIST_RE.search(text)
    home = re.sub(r"^ل\\s*ـ?\\s*", "", picked.group("one").strip(" .،:|-"))
    away = re.sub(r"^ل\\s*ـ?\\s*", "", picked.group("two").strip(" .،:|-"))'''
s = s.replace(old_parse, new_parse, 1)

# 4) candidate dict additions
old_cand = '''                    "post_url": post["url"],
                    "channel": handle,
                    "channels": [handle],
                    "sources_count": 1,
                    "alt_posts": [post["url"]],'''
assert old_cand in s, "candidate block missing"
new_cand = '''                    "post_url": post["url"],
                    "telegram_link": post["url"],
                    "fingerprint": key,
                    "channel": handle,
                    "channels": [handle],
                    "sources": [post["url"]],
                    "sources_count": 1,
                    "alt_posts": [post["url"]],'''
s = s.replace(old_cand, new_cand, 1)

# 5) merge branch: sources
old_merge = '''                    existing["channels"] = channels
                    existing["sources_count"] = len([c for c in channels if c])
                    alts = list(existing.get("alt_posts") or [existing.get("post_url")])
                    if post["url"] not in alts:
                        alts.append(post["url"])
                    existing["alt_posts"] = alts[:8]'''
assert old_merge in s, "merge block missing"
new_merge = '''                    existing["channels"] = channels
                    sources = list(existing.get("sources") or existing.get("alt_posts") or [existing.get("post_url")])
                    if post["url"] and post["url"] not in sources:
                        sources.append(post["url"])
                    existing["sources"] = sources[:12]
                    existing["sources_count"] = len(existing["sources"])
                    alts = list(existing.get("alt_posts") or [existing.get("post_url")])
                    if post["url"] not in alts:
                        alts.append(post["url"])
                    existing["alt_posts"] = alts[:12]'''
s = s.replace(old_merge, new_merge, 1)

old_skip = '''                            if field in ("channels", "sources_count", "merge_base", "id", "media_local",
                                         "media_url", "media_status", "media_size", "alt_posts"):'''
assert old_skip in s, "skip fields missing"
new_skip = '''                            if field in ("channels", "sources_count", "merge_base", "id", "media_local",
                                         "media_url", "media_status", "media_size", "alt_posts",
                                         "sources", "fingerprint", "telegram_link"):'''
s = s.replace(old_skip, new_skip, 1)

old_after = '''                        existing["channels"] = channels
                        existing["sources_count"] = len([c for c in channels if c])'''
assert old_after in s, "after-merge block missing"
new_after = '''                        existing["channels"] = channels
                        existing["sources"] = sources[:12]
                        existing["sources_count"] = len(existing["sources"])'''
s = s.replace(old_after, new_after, 1)

# 6) normalize after media loop
old_norm = '''    for clip in ordered:
        if clip.get("media_local") and not clip.get("media_url"):
            clip["media_url"] = clip["media_local"]
            clip["media_status"] = "local"
        if clip.get("media_url") and not clip.get("media_kind"):
            clip["media_kind"] = "video"'''
assert old_norm in s, "norm block missing"
new_norm = '''    for clip in ordered:
        if clip.get("media_local") and not clip.get("media_url"):
            clip["media_url"] = clip["media_local"]
            clip["media_status"] = "local"
        if clip.get("media_url") and not clip.get("media_kind"):
            clip["media_kind"] = "video"
        # المتطلبات: sources[] بروابط بديلة + telegram_link + بصمة
        if not clip.get("telegram_link"):
            clip["telegram_link"] = clip.get("post_url")
        merged_sources: list[str] = []
        for u in [clip.get("post_url")] + list(clip.get("alt_posts") or []) + list(clip.get("sources") or []):
            if u and u not in merged_sources:
                merged_sources.append(u)
        clip["sources"] = merged_sources[:12]
        clip["sources_count"] = len(clip["sources"])
        if not clip.get("fingerprint"):
            clip["fingerprint"] = clip.get("id")'''
s = s.replace(old_norm, new_norm, 1)

p.write_text(s, encoding="utf-8")
print("collect_telegram.py updated")

q = pathlib.Path("scripts/link_goal_clips.py")
t = q.read_text(encoding="utf-8")
t = t.replace('import json, re, difflib, collections, os', 'import json, re, difflib, collections, os, datetime', 1)
old_conf = '            c["match_confidence"] = round(score, 2)'
assert old_conf in t, "conf line missing"
t = t.replace(old_conf, '            c["match_confidence"] = round(score, 2)\n            c["confidence"] = round(score, 2)', 1)
old_un = '            c["match_in_fixtures"] = False\n            c["match_confidence"] = 0.0'
assert old_un in t, "unlinked block missing"
t = t.replace(old_un, '            c["match_in_fixtures"] = False\n            c["match_confidence"] = 0.0\n            c["confidence"] = 0.0', 1)
t = t.replace('    gc["updated_at"] = "2026-12-17T13:50:00+02:00"',
              '    gc["updated_at"] = datetime.datetime.now(datetime.timezone(datetime.timedelta(hours=2))).isoformat(timespec="seconds")', 1)
old_save = '    save("goal_clips.json", gc)'
new_save = '''    for c in clips:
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
    save("goal_clips.json", gc)'''
assert old_save in t, "save line missing"
t = t.replace(old_save, new_save, 1)
q.write_text(t, encoding="utf-8")
print("link_goal_clips.py updated")
