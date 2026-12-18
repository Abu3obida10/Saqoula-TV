import pathlib

p = pathlib.Path('scripts/espn_api.py')
s = p.read_text(encoding='utf-8')
old = '''                ref = None
                for it in (p.get("items") if isinstance(p, dict) else None) or []:
                    if isinstance(it, dict):
                        pos = it.get("position") if isinstance(it.get("position"), dict) else {}
                        role = (clean(pos.get("name")) or clean(pos.get("abbreviation")) or "").lower()
                        if "referee" in role and "assistant" not in role and "var" not in role:
                            ref = clean(it.get("displayName")) or clean(it.get("fullName"))
                            break'''
new = '''                ref = None
                items = p.get("items") if isinstance(p, dict) else None
                if isinstance(items, list):
                    followed = []
                    for it in items[:4]:
                        if isinstance(it, dict) and it.get("$ref"):
                            follow = get_json(it["$ref"], log, f"official_ref:{ev['espn_id']}", timeout=12)
                            if isinstance(follow, dict):
                                followed.append(follow)
                        elif isinstance(it, dict):
                            followed.append(it)
                    for it in followed:
                        pos = it.get("position") if isinstance(it.get("position"), dict) else {}
                        if isinstance(pos, dict) and pos.get("$ref"):
                            pp = get_json(pos["$ref"], log, f"official_pos:{ev['espn_id']}", timeout=12)
                            if isinstance(pp, dict):
                                pos = pp
                        role = (clean(pos.get("name")) or clean(pos.get("abbreviation")) or "").lower()
                        if "referee" in role and "assistant" not in role and "var" not in role:
                            ref = clean(it.get("displayName")) or clean(it.get("fullName"))
                            break
                    if ref is None and len(followed) == 1:
                        only = followed[0]
                        ref = clean(only.get("displayName")) or clean(only.get("fullName"))'''
if old not in s:
    # جرّب مطابقة أخف لو المسافات مختلفة
    import re
    m = re.search(r'                ref = None\n                for it in .*?break\n', s, flags=re.S)
    if not m:
        raise SystemExit('officials anchor not found')
    s = s[:m.start()] + new + '\n' + s[m.end():]
else:
    s = s.replace(old, new, 1)
s = s.replace('if off_calls >= 20:', 'if off_calls >= 12:', 1)
p.write_text(s, encoding='utf-8')
print('patched officials')
