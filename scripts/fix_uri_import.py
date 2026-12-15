import re

p = "app/src/main/java/com/saqoula/tv/ui/HomeScreen.kt"
s = open(p, encoding="utf-8").read()
if "import android.net.Uri" not in s:
    s = s.replace("import android.content.Intent\n", "import android.content.Intent\nimport android.net.Uri\n", 1)
    if "import android.net.Uri" not in s:
        raise SystemExit("FAIL import not added")
    open(p, "w", encoding="utf-8").write(s)
    print("uri import added")
else:
    print("already there")

g = "app/build.gradle.kts"
t = open(g, encoding="utf-8").read()
m = re.search(r"versionCode = (\d+)", t)
cur = int(m.group(1))
t = t.replace("versionCode = %d" % cur, "versionCode = %d" % (cur + 1), 1)
open(g, "w", encoding="utf-8").write(t)
print("versionCode", cur, "->", cur + 1)
