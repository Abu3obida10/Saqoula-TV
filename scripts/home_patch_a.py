import re, sys

REPO = "."
src_path = REPO + "/app/src/main/java/com/saqoula/tv/ui/HomeScreen.kt"
text = open(src_path, encoding="utf-8").read()
orig = text

def once(old, new, label):
    global text
    n = text.count(old)
    if n != 1:
        raise SystemExit("FAIL %s: count=%d" % (label, n))
    text = text.replace(old, new, 1)
    print("ok", label)

# ---------- imports ----------
once("import android.content.Context\n",
     "import android.content.Context\nimport android.content.Intent\n", "import Intent")
once("import android.net.NetworkCapabilities\n",
     "import android.net.NetworkCapabilities\nimport android.widget.Toast\n", "import Toast")
once("import androidx.compose.foundation.rememberScrollState\n", "", "drop rememberScrollState")
once("import androidx.compose.foundation.verticalScroll\n", "", "drop verticalScroll")
once("import androidx.compose.foundation.border\n",
     "import androidx.compose.foundation.border\nimport androidx.compose.foundation.text.BasicTextField\n", "import BasicTextField")
once("import androidx.compose.foundation.layout.padding\n",
     "import androidx.compose.foundation.layout.heightIn\nimport androidx.compose.foundation.layout.padding\n", "import heightIn")
once("import androidx.compose.runtime.Composable\n",
     "import androidx.compose.runtime.Composable\nimport androidx.compose.runtime.CompositionLocalProvider\n", "import CLP")
once("import androidx.compose.ui.graphics.Color\n",
     "import androidx.compose.ui.graphics.Color\nimport androidx.compose.ui.graphics.SolidColor\n", "import SolidColor")
once("import androidx.compose.ui.unit.IntOffset\n",
     "import androidx.compose.ui.unit.Density\nimport androidx.compose.ui.unit.IntOffset\n", "import Density")
