import json, pathlib, datetime

dead = {"koora4news", "thepremiersleague", "worldcupsgoalz"}
now = datetime.datetime.now(datetime.timezone(datetime.timedelta(hours=2))).isoformat(timespec="seconds")

p = pathlib.Path("scripts/collect_telegram.py")
s = p.read_text(encoding="utf-8")
for h in sorted(dead):
    line = f'    {{"handle": "{h}", "kind": "goals"}},\n'
    assert line in s, f"missing seed line for {h}"
    s = s.replace(line, "", 1)
p.write_text(s, encoding="utf-8")
print("collect_telegram seeds cleaned")

q = pathlib.Path("docs/data/telegram_sources.json")
d = json.loads(q.read_text(encoding="utf-8"))
d["channels"] = [c for c in d.get("channels", []) if c.get("handle") not in dead]
d["channels_count"] = len(d["channels"])
d["updated_at"] = now
q.write_text(json.dumps(d, ensure_ascii=False, indent=2) + "\n", encoding="utf-8")
print("sources now", d["channels_count"])
