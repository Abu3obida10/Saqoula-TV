#!/usr/bin/env python3
"""Fix tg-userbot.yml commit step: drop git reset --soft, use safe rebase loop."""
import re
from pathlib import Path

pat = re.compile(r"^ {10}for attempt in 1 2 3; do\n(?:^.*\n)*?^ {10}exit 1$", re.M)
t = Path(".github/workflows/tg-userbot.yml").read_text(encoding="utf-8")


def build(m):
    keep = [ln for ln in m.group(0).splitlines()
            if ("git add" in ln or "git diff --staged" in ln or "git commit -m" in ln)]
    keep = [ln[2:] if ln.startswith("            ") else ln for ln in keep]
    tail = [
        "          for attempt in 1 2 3 4 5; do",
        "            git fetch origin main",
        "            if git pull --rebase --autostash -X ours origin main; then",
        "              if git push origin HEAD:main; then exit 0; fi",
        "            else",
        "              git rebase --abort || true",
        "            fi",
        "            sleep 12",
        "          done",
        "          echo \"تعذر الدفع بعد 5 محاولات\"",
        "          exit 1",
    ]
    return "\n".join(keep + tail)


n = len(list(pat.finditer(t)))
t2 = pat.sub(build, t)
assert n == 2, "expected 2 blocks, got %d" % n
assert "reset --soft" not in t2 and "git merge" not in t2
assert "pull --rebase --autostash -X ours origin main" in t2
Path(".github/wf_fix").mkdir(parents=True, exist_ok=True)
Path(".github/wf_fix/tg-userbot.yml").write_text(t2, encoding="utf-8")
print("tg-userbot.yml fixed_written")
Path("scripts/_fix_tg_userbot.py").unlink()
