#!/usr/bin/env python3
import pathlib, sys

root = pathlib.Path(sys.argv[1] if len(sys.argv) > 1 else ".").resolve()

p = root / "scripts" / "tg_userbot_goals.py"
s = p.read_text(encoding="utf-8")

def must_replace(text, old, new, label):
    if old not in text:
        raise SystemExit("MISSING [" + label + "]")
    return text.replace(old, new, 1)

s = must_replace(
    s,
    'CUTOFF_HOURS = 72\nMSG_LIMIT = int(os.environ.get("TG_USERBOT_MSG_LIMIT") or "80")\nMAX_DOWNLOADS = int(os.environ.get("TG_USERBOT_MAX_DOWNLOADS") or "50")\n',
    'CUTOFF_HOURS = int(os.environ.get("TG_USERBOT_CUTOFF_HOURS") or "168")\nKEEP_HOURS = int(os.environ.get("TG_USERBOT_KEEP_HOURS") or str(CUTOFF_HOURS))\nMSG_LIMIT = int(os.environ.get("TG_USERBOT_MSG_LIMIT") or "500")\nMAX_DOWNLOADS = int(os.environ.get("TG_USERBOT_MAX_DOWNLOADS") or "20")\nMAX_CLIPS_BYTES = int(os.environ.get("TG_USERBOT_MAX_CLIPS_BYTES") or "3000000")\n',
    "tg-config",
)

old_folder_block = '''            print(
                f"folder_ok: {folder_info['name']} (id={folder_info['id']}) | "
                f"{len(targets)} شات في الفولدر"
            )
'''
new_folder_block = old_folder_block + '''            sources = load_json(SOURCES_PATH, {})
            handles: list[str] = []
            if isinstance(sources, dict):
                for item in sources.get("channels") or []:
                    if isinstance(item, dict) and item.get("handle") and item.get("kind") != "private":
                        handles.append(item["handle"])
            if not handles:
                handles = [seed["handle"] for seed in SEED_CHANNELS]
            added_sources = 0
            for handle in handles:
                try:
                    entity = await client.get_entity(handle)
                except Exception as error:  # noqa: BLE001
                    errors.append({"channel": handle, "error": type(error).__name__})
                    continue
                pid = int(entity.id)
                if pid in seen_ids:
                    continue
                seen_ids.add(pid)
                targets.append((entity, handle, False))
                added_sources += 1
            try:
                async for dialog in client.iter_dialogs():
                    entity = dialog.entity
                    if not (dialog.is_channel or dialog.is_group):
                        continue
                    pid = int(entity.id)
                    if pid in seen_ids:
                        continue
                    seen_ids.add(pid)
                    targets.append(
                        (entity, _channel_label(entity), not bool(getattr(entity, "username", None)))
                    )
            except Exception as error:  # noqa: BLE001
                errors.append({"channel": "dialogs", "error": type(error).__name__})
            print(f"wide_ok: +{added_sources} مصدر | إجمالي {len(targets)} شات")
'''
s = must_replace(s, old_folder_block, new_folder_block, "tg-folder-union")
s = must_replace(
    s,
    '        window_start = now - dt.timedelta(hours=GOAL_WINDOW_HOURS)\n',
    '        window_start = now - dt.timedelta(hours=KEEP_HOURS)\n',
    "tg-download-window",
)
s = must_replace(
    s,
    '                "window_hours": GOAL_WINDOW_HOURS,\n',
    '                "window_hours": KEEP_HOURS,\n',
    "tg-payload-window",
)
s = must_replace(
    s,
    '            len(json.dumps(payload_for(kept), ensure_ascii=False).encode("utf-8")) > MAX_CLIPS_JSON_BYTES\n',
    '            len(json.dumps(payload_for(kept), ensure_ascii=False).encode("utf-8")) > MAX_CLIPS_BYTES\n',
    "tg-clips-bytes",
)
s = must_replace(
    s,
    '            "clips_total": len(kept),\n',
    '            "clips_total": len(kept),\n            "cutoff_hours": CUTOFF_HOURS,\n            "keep_hours": KEEP_HOURS,\n',
    "tg-payload-meta",
)
s = must_replace(
    s,
    '            "items": userbot_posts[-600:],\n',
    '            "items": userbot_posts[-4000:],\n',
    "tg-posts-cap",
)
p.write_text(s, encoding="utf-8")
print("patched", p)

p = root / "scripts" / "goal_alternatives.py"
s = p.read_text(encoding="utf-8")

idx = s.find("def norm(s):")
end = s.find("def sim(a, b):", idx)
assert idx != -1 and end != -1, "norm/sim not found"
norm_block = s[idx:end]
if "fix_mojibake" not in norm_block:
    if "    s = str(s)\n" in norm_block:
        norm_block = norm_block.replace("    s = str(s)\n", "    s = fix_mojibake(str(s))\n", 1)
    else:
        raise SystemExit("norm body not matched")
helpers = '''def fix_mojibake(value):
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


'''
if "def team_display(s):" not in s:
    s = s[:idx] + helpers + norm_block + s[end:]

idx = s.find("def player_sim(a, b):")
if idx != -1 and "def team_sim(a, b):" not in s:
    team_sim = '''def team_sim(a, b):
    a, b = team_norm(a), team_norm(b)
    if not a or not b:
        return 0.0
    if a == b:
        return 1.0
    if a in b or b in a:
        return 0.92
    return difflib.SequenceMatcher(None, a, b).ratio()


'''
    s = s[:idx] + team_sim + s[idx:]

idx = s.find("def same_teams(clip, post):")
end = s.find("def post_matches(clip, post):", idx)
assert idx != -1 and end != -1, "same_teams not found"
block = s[idx:end].replace("sim(", "team_sim(")
s = s[:idx] + block + s[end:]

idx = s.find("def build_sources(clip, posts, web_items):")
assert idx != -1, "build_sources not found"
dedupe = '''def clip_quality(c):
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


'''
if "def dedupe_clips(items):" not in s:
    s = s[:idx] + dedupe + s[idx:]

s = must_replace(
    s,
    '    items = gc.get("items") or []\n',
    '    items = gc.get("items") or []\n    clips_before_dedupe = len(items)\n    items, duplicates_merged = dedupe_clips(items)\n',
    "alt-items",
)
s = must_replace(
    s,
    '            q = dict(p)\n            q["_via"] = src_name\n',
    '            q = dict(p)\n            for field in ("raw_text", "player_ar", "assist_ar", "scoring_team", "opponent", "home_ar", "away_ar"):\n                if isinstance(q.get(field), str):\n                    q[field] = fix_mojibake(q[field])\n            q["_via"] = src_name\n',
    "alt-posts",
)
s = must_replace(
    s,
    '        c["alt_posts"] = [s["url"] for s in sources if s["type"] == "telegram"]\n',
    '        c["alt_posts"] = [s["url"] for s in sources if s["type"] == "telegram"]\n        tg_posts = [s for s in sources if s["type"] == "telegram"]\n        if len(tg_posts) > 1:\n            multi_telegram += 1\n        elif len(tg_posts) == 1:\n            single_telegram += 1\n        for ch in (c.get("channels") or [c.get("channel")]):\n            if ch:\n                channels_with_goals[ch] += 1\n        if "OffsideOffside1" in (c.get("channels") or [c.get("channel")]):\n            media_offside_goals += 1\n            if len(tg_posts) > 1:\n                media_offside_multi += 1\n',
    "alt-loop",
)
if "    multi_telegram = 0\n" not in s:
    anchor = '    fallback_goals = 0\n' if '    fallback_goals = 0\n' in s else '    cdn_dead_candidates = 0\n'
    s = must_replace(
        s,
        anchor,
        anchor + '    multi_telegram = 0\n    single_telegram = 0\n    media_offside_goals = 0\n    media_offside_multi = 0\n    channels_with_goals = collections.Counter()\n',
        "alt-init",
    )
s = must_replace(
    s,
    '        "goals": len(items),\n        "posts_pool": len(posts),\n',
    '        "goals": len(items),\n        "duplicates_merged": duplicates_merged,\n        "clips_before_dedupe": clips_before_dedupe,\n        "posts_pool": len(posts),\n        "goals_with_multiple_telegram_posts": multi_telegram,\n        "goals_with_one_telegram_post": single_telegram,\n        "media_offside_goals": media_offside_goals,\n        "media_offside_goals_with_alternative": media_offside_multi,\n        "channels_with_goals": dict(channels_with_goals.most_common()),\n',
    "alt-stats",
)
p.write_text(s, encoding="utf-8")
print("patched", p)

p = root / ".github" / "workflows" / "tg-userbot.yml"
s = p.read_text(encoding="utf-8")
if "TG_USERBOT_CUTOFF_HOURS" not in s:
    anchor = '      TG_USERBOT_FOLDER: ${{ inputs.folder }}\n'
    s = must_replace(
        s,
        anchor,
        anchor + '      TG_USERBOT_CUTOFF_HOURS: "168"\n      TG_USERBOT_KEEP_HOURS: "168"\n      TG_USERBOT_MSG_LIMIT: "500"\n      TG_USERBOT_MAX_DOWNLOADS: "20"\n      TG_USERBOT_MAX_CLIPS_BYTES: "3000000"\n',
        "wf-env",
    )
p.write_text(s, encoding="utf-8")
print("patched", p)
