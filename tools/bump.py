"""رفع النسخة فوق أي رقم موجود على main وقت التشغيل."""
import re

PATH = "app/build.gradle.kts"
with open(PATH, encoding="utf-8") as handle:
    text = handle.read()

code = int(re.search(r"versionCode = (\d+)", text).group(1)) + 1
name = re.search(r'versionName = "([0-9.]+)"', text).group(1)
parts = name.split(".")
new_name = "%s.%d.0" % (parts[0], int(parts[1]) + 1)

text = re.sub(r"versionCode = \d+", "versionCode = %d" % code, text, count=1)
text = re.sub(r'versionName = "[0-9.]+"', 'versionName = "%s"' % new_name, text, count=1)

with open(PATH, "w", encoding="utf-8") as handle:
    handle.write(text)

print("version:", new_name, code)
