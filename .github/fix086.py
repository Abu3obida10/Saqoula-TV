import pathlib
import re

p = pathlib.Path('.github/apply_086.py')
t = p.read_text(encoding='utf-8')
marker = '# --- version bump above whatever is on main right now ---'
idx = t.index(marker)
tail = r'''# --- version bump above whatever is on main right now ---
p = pathlib.Path('app/build.gradle.kts')
t = p.read_text(encoding='utf-8')
m_name = re.search(r'versionName\s*=\s*"([^"]+)"', t)
m_code = re.search(r'versionCode\s*=\s*(\d+)', t)
assert m_name and m_code, 'version anchors'
name = m_name.group(1)
parts = [int(x) for x in name.split('.')] if re.fullmatch(r'\d+\.\d+\.\d+', name) else [0, 85, 2]
if tuple(parts) < (0, 86, 0):
    new_name = '0.86.0'
else:
    parts[2] += 1
    new_name = '.'.join(str(x) for x in parts)
new_code = int(m_code.group(1)) + 1
t = t.replace(m_name.group(0), 'versionName = "' + new_name + '"', 1)
t = t.replace(m_code.group(0), 'versionCode = ' + str(new_code), 1)
p.write_text(t, encoding='utf-8')
print('version bumped', name, '->', new_name, 'code', m_code.group(1), '->', new_code)
'''
p.write_text(t[:idx] + tail, encoding='utf-8')
print('script tail fixed')
