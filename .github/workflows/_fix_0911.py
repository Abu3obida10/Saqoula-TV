import re, sys
from pathlib import Path
root = Path(sys.argv[1] if len(sys.argv) > 1 else ".")
p = root / "app/src/main/java/com/saqoula/tv/ui/TvInputLauncher.kt"
p.write_text('''package com.saqoula.tv.ui

import android.content.Context
import android.content.Intent
import android.media.tv.TvContract
import android.media.tv.TvInputManager

internal object TvInputLauncher {
    fun openInput(context: Context, input: String): Boolean {
        return try {
            val wanted = input.trim().takeIf { it == "1" || it == "2" } ?: return false
            val manager = context.getSystemService(Context.TV_INPUT_SERVICE) as? TvInputManager
                ?: return false
            val info = manager.tvInputList.firstOrNull { item -> matchesInput(item.id, wanted) }
                ?: return false
            val uri = TvContract.buildChannelUriForPassthroughInput(info.id)
            val intent = Intent(Intent.ACTION_VIEW, uri).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            if (intent.resolveActivity(context.packageManager) == null) return false
            context.startActivity(intent)
            true
        } catch (error: Exception) {
            false
        }
    }

    private fun matchesInput(id: String?, wanted: String): Boolean {
        val raw = id?.trim()?.lowercase() ?: return false
        val n = raw.replace("-", "").replace("_", "").replace(" ", "")
        return n.endsWith("hdmi$wanted") || n.endsWith(":$wanted") ||
            n.endsWith("/$wanted") || n.endsWith("in$wanted")
    }
}
''', encoding="utf-8")
bp = root / "app/build.gradle.kts"
bt = bp.read_text(encoding="utf-8")
mc = re.search(r"versionCode = (\d+)", bt)
mn = re.search(r'versionName = "(\d+)\.(\d+)\.(\d+)"', bt)
if not mc or not mn: raise SystemExit("version missing")
new_name = "%s.%s.%d" % (mn.group(1), mn.group(2), int(mn.group(3)) + 1)
bt = re.sub(r"versionCode = \d+", "versionCode = %d" % (int(mc.group(1)) + 1), bt, count=1)
bt = re.sub(r'versionName = "[^"]+"', 'versionName = "%s"' % new_name, bt, count=1)
bp.write_text(bt, encoding="utf-8")
for rel in (".github/workflows/_fix_0911.py", ".github/workflows/_fix_0911.yml"):
    w = root / rel
    if w.exists(): w.unlink()
print("FIXED", new_name)
