#!/usr/bin/env python3
"""0.90.x: أزرار HDMI 1/2 تفتح إعدادات مدخلات التلفاز + شريط الإذاعة في الهيدر + زر تفعيل الدخول مكانه."""
import base64, json, pathlib, zlib

ROOT = pathlib.Path(__file__).resolve().parents[1]
PAIRS_Z = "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"


def main() -> None:
    pairs = json.loads(zlib.decompress(base64.b64decode(PAIRS_Z)).decode("utf-8"))
    for rel, reps in pairs.items():
        path = ROOT / rel
        text = path.read_text(encoding="utf-8")
        for old, new in reps:
            if old not in text:
                raise SystemExit("ANCHOR NOT FOUND in " + rel + ": " + old[:90])
            text = text.replace(old, new, 1)
        path.write_text(text, encoding="utf-8")
        print("patched", rel, len(text))
    gradle = ROOT / "app" / "build.gradle.kts"
    lines = gradle.read_text(encoding="utf-8").splitlines(keepends=True)
    code = None
    name = None
    out = []
    for line in lines:
        stripped = line.strip()
        if stripped.startswith("versionCode") and "=" in stripped and code is None:
            prefix, val = line.split("versionCode", 1)
            digits = "".join(ch for ch in val if ch.isdigit())
            new_code = int(digits) + 1
            code = new_code
            out.append(prefix + "versionCode = " + str(new_code) + "\n")
        elif stripped.startswith("versionName") and "=" in stripped and name is None:
            prefix, val = line.split("versionName", 1)
            q1 = val.find('"')
            q2 = val.find('"', q1 + 1)
            old_name = val[q1 + 1:q2]
            parts = old_name.split(".")
            while len(parts) < 3:
                parts.append("0")
            parts[-1] = str(int(parts[-1]) + 1)
            new_name = ".".join(parts)
            name = new_name
            out.append(prefix + "versionName = \"" + new_name + "\"\n")
        else:
            out.append(line)
    if code is None or name is None:
        raise SystemExit("version fields not found")
    gradle.write_text("".join(out), encoding="utf-8")
    print("version", name, code)
    for rel in ("scripts/_apply_hdmi_home.py", ".github/workflows/_apply-hdmi-home.yml"):
        target = ROOT / rel
        if target.exists():
            target.unlink()
            print("removed", rel)


if __name__ == "__main__":
    main()
