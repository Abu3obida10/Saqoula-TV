from pathlib import Path
p = Path('scripts/_tmp_fix_rich.py')
s = p.read_text()
old1 = '    for player_id, entry in players.items():\n        if not entry.get("image"):\n            old = prev_images.get(str(player_id))\n            if old:\n                entry["image"] = old.get("image")\n                if old.get("image_source"):\n                    entry["image_source"] = old.get("image_source")\n'
new1 = '    for player_id, entry in players.items():\n        if not entry.get("image"):\n            old = prev_images.get(str(player_id))\n            if old:\n                entry["image"] = old.get("image")\n                if old.get("image_source"):\n                    entry["image_source"] = old.get("image_source")\n    if isinstance(prev_players, dict):\n        for pid_raw, row in prev_players.items():\n            pid = int_value(pid_raw)\n            tid = int_value(row.get("team_id")) if isinstance(row, dict) else None\n            if pid is None or pid in players or tid not in teams:\n                continue\n            entry = dict(row)\n            entry.pop("team", None)\n            entry.pop("team_name_ar", None)\n            entry["team_id"] = tid\n            players[pid] = entry\n'
if old1 in s:
    s = s.replace(old1, new1)
old2 = '(DATA/"players_rich.json").write_text(json.dumps(pp, ensure_ascii=False, separators=(",", ":")) + chr(10))'
new2 = 'obp = json.loads(git_file(B, "docs/data/players_rich.json")).get("players") or {}\nfor pid, row in obp.items():\n    if pid not in (pp.get("players") or {}) and isinstance(row, dict):\n        pp.setdefault("players", {})[pid] = row\n(DATA/"players_rich.json").write_text(json.dumps(pp, ensure_ascii=False, separators=(",", ":")) + chr(10))'
if old2 in s:
    s = s.replace(old2, new2)
import re
s = re.sub(r'for f in \("\.github/workflows/tmp-fix-rich\.yml", [^)]*\):', 'for f in (".github/workflows/tmp-fix-rich.yml", "scripts/_tmp_fix_rich.py", "scripts/_tmp_patch_merge.py", "scripts/_tmp_patch_restore.py"):', s)
p.write_text(s)
print('patched restore')
