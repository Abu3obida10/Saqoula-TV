#!/usr/bin/env python3
"""One-off repair 2026-12-18: restore channels + merge scripts + safe git logic in data workflows."""
from __future__ import annotations

import json
import re
import subprocess
from datetime import datetime, timezone
from pathlib import Path

GOOD = "1462305ff78ae5ae9b5b615cfc4aa76b81653b8f"
BASE = "7b7427d3529cef28b1c3c3a22941e39d62b6ae29"
CLOBBER = "af08a3cfc1d54d3ddd5611781c85c3c0e086fee4"
MERGE = "d79996f973122fcc5307fa6b22e14cb0d3981183"

FIELDS = ("channel", "channel_ar", "channel_en", "platform", "platform_ar", "channel_source",
          "satellites", "satellites_worker", "channels", "channels_updated_at",
          "commentator", "commentator_ar", "commentator_ar_source", "commentators",
          "referee", "referee_ar", "referee_ar_source", "venue", "venue_ar", "venue_ar_source",
          "lineups_available", "lineups_365", "lineups_worker", "lineup_source",
          "last5_home", "last5_away", "standings_home", "standings_away",
          "field_sources", "field_proofs", "home_ar", "away_ar", "home_logo", "away_logo")
NAME_FIELDS = ("channel", "channel_ar")
THREE = {4732584, 4732585, 4886715}
SCRIPTS = ["scripts/preserve_fields.py", "scripts/collect_fixtures.py",
           "scripts/collect_results_upcoming.py", "scripts/fill_gaps.py"]

LOOP = [
    "          for attempt in 1 2 3 4 5; do",
    "            git fetch origin main",
    "            if git pull --rebase --autostash -X ours origin main; then",
    "              if git push origin HEAD:main; then exit 0; fi",
    "            else",
    "              git rebase --abort || true",
    "            fi",
    "            sleep 15",
    "          done",
    "          echo \"تعذر الدفع بعد 5 محاولات\"",
    "          exit 1",
]

BLOCK_RE = re.compile(r"^ {10}for attempt in 1 2 3; do\n(?:^.*\n)*?^ {10}exit 1$", re.M)


def git_show(rev, path):
    r = subprocess.run(["git", "show", "%s:%s" % (rev, path)], capture_output=True)
    return r.stdout if r.returncode == 0 else None


def filled(v):
    return not (v is None or v == "" or v == [] or v == {})


def mangled(v):
    return isinstance(v, str) and (" · " in v or v.strip() in ("تطبيق", "معلق", "قناة"))


def clean_channel(v):
    return filled(v) and not mangled(v)


def clean_channels(rows):
    return sum(1 for r in rows if isinstance(r, dict) and clean_channel(r.get("channel")))


def restore_scripts(report):
    out = {}
    conflicts = []
    for sp in SCRIPTS:
        good = git_show(GOOD, sp)
        base = git_show(BASE, sp)
        p = Path(sp)
        cur = p.read_bytes() if p.exists() else None
        if good is None:
            out[sp] = "missing_in_good_commit"
            continue
        if cur == good:
            out[sp] = "already_good"
        elif cur is None:
            p.parent.mkdir(parents=True, exist_ok=True)
            p.write_bytes(good)
            out[sp] = "created"
        elif base is not None and cur == base:
            p.write_bytes(good)
            out[sp] = "restored_exact"
        else:
            tmp = Path("/tmp/_mf")
            tmp.mkdir(exist_ok=True)
            (tmp / "cur").write_bytes(cur)
            (tmp / "base").write_bytes(base or b"")
            (tmp / "good").write_bytes(good)
            r = subprocess.run(["git", "merge-file", "-p", str(tmp / "cur"), str(tmp / "base"), str(tmp / "good")], capture_output=True)
            if r.returncode == 0 and r.stdout:
                p.write_bytes(r.stdout)
                out[sp] = "merged_clean"
            else:
                conflicts.append(sp)
                out[sp] = "conflict_kept_main"
    report["scripts"] = out
    report["script_conflicts"] = conflicts


def merge_fixtures(report):
    fx_path = Path("docs/data/fixtures.json")
    raw = fx_path.read_text(encoding="utf-8")
    fx = json.loads(raw)
    old = json.loads(git_show(GOOD, "docs/data/fixtures.json").decode("utf-8"))
    up = json.loads(Path("docs/data/fixtures_upcoming.json").read_text(encoding="utf-8"))

    def by_id(doc):
        d = {}
        for r in (doc.get("matches") or []):
            if isinstance(r, dict) and r.get("game_id") is not None:
                try:
                    d[int(r["game_id"])] = r
                except Exception:
                    pass
        return d

    rows = fx.get("matches") or []
    old_by = by_id(old)
    up_by = by_id(up)
    res_before = json.dumps(fx.get("results"), ensure_ascii=False, sort_keys=True)
    before = clean_channels(rows)
    kept = 0
    forced = 0
    for r in rows:
        gid = r.get("game_id")
        if gid is None:
            continue
        gid = int(gid)
        o = old_by.get(gid)
        if o:
            for f in FIELDS:
                v = o.get(f)
                if not filled(v):
                    continue
                if f in NAME_FIELDS and mangled(v):
                    continue
                curv = r.get(f)
                if (not filled(curv)) or (f in NAME_FIELDS and mangled(curv)):
                    r[f] = v
                    kept += 1
        if gid in THREE:
            u = up_by.get(gid)
            if u:
                for f in FIELDS:
                    v = u.get(f)
                    if not filled(v):
                        continue
                    if f in NAME_FIELDS and mangled(v):
                        continue
                    r[f] = v
                    forced += 1
    after = clean_channels(rows)
    m = re.match(r"^\{\r?\n( +)\"", raw)
    indent = len(m.group(1)) if m else None
    if indent:
        out = json.dumps(fx, ensure_ascii=False, indent=indent)
    else:
        out = json.dumps(fx, ensure_ascii=False, separators=(",", ":"))
    if raw.endswith("\n"):
        out += "\n"
    fx_path.write_text(out, encoding="utf-8")
    missing = [r.get("game_id") for r in rows if not clean_channel(r.get("channel"))]
    report["fixtures"] = {
        "matches": len(rows),
        "with_channel_before": before,
        "with_channel_after": after,
        "fields_filled": kept,
        "three_names_forced": forced,
        "missing_channel_ids": missing[:50],
        "results_count": len(fx.get("results") or []),
        "results_untouched": json.dumps(fx.get("results"), ensure_ascii=False, sort_keys=True) == res_before,
    }


def restore_merge_report(report):
    good = git_show(GOOD, "docs/data/channels_merge_report.json")
    if good is None:
        report["merge_report"] = "missing_in_good_commit"
        return
    doc = json.loads(good.decode("utf-8"))
    doc["reapplied"] = {
        "reapplied_at_utc": datetime.now(timezone.utc).strftime("%Y-%m-%dT%H:%M:%SZ"),
        "restored_from_commit": GOOD,
        "note": "restored after af08a3cf (telegram.yml commit step: git reset --soft origin/main on a stale checkout) reverted commit 1462305; d79996f merge inherited that tree",
    }
    Path("docs/data/channels_merge_report.json").write_text(json.dumps(doc, ensure_ascii=False, indent=2) + "\n", encoding="utf-8")
    report["merge_report"] = "restored"


def fix_workflows(report):
    out = {}
    new_block = "\n".join(LOOP)
    for wf in ("collect.yml", "news.yml", "enrich.yml"):
        p = Path(".github/workflows") / wf
        t = p.read_text(encoding="utf-8")
        ms = list(BLOCK_RE.finditer(t))
        if len(ms) != 1:
            out[wf] = "skip_matches=%d" % len(ms)
            continue
        t2 = BLOCK_RE.sub(new_block, t, count=1)
        ok = ("reset --soft" not in t2) and ("git merge" not in t2) and ("pull --rebase --autostash -X ours origin main" in t2)
        p.write_text(t2, encoding="utf-8")
        out[wf] = "patched" if ok else "patched_check_failed"

    p = Path(".github/workflows/telegram.yml")
    t = p.read_text(encoding="utf-8")

    def build(m):
        keep = [ln for ln in m.group(0).splitlines()
                if ("git add" in ln or "git diff --staged" in ln or "git commit -m" in ln)]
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

    n = len(list(BLOCK_RE.finditer(t)))
    t2 = BLOCK_RE.sub(build, t)
    ok = ("reset --soft" not in t2) and ("git merge" not in t2) and ("pull --rebase --autostash -X ours origin main" in t2)
    p.write_text(t2, encoding="utf-8")
    out["telegram.yml"] = ("patched_blocks=%d" % n) if ok else "patched_check_failed_blocks=%d" % n
    report["workflows"] = out


def main():
    report = {
        "generated_at_utc": datetime.now(timezone.utc).strftime("%Y-%m-%dT%H:%M:%SZ"),
        "restored_from_commit": GOOD,
        "lost_in_commits": [CLOBBER, MERGE],
        "cause": "telegram.yml commit step ran git reset --soft origin/main on a stale checkout then git add -A docs/data + commit: the commit recorded the old worktree tree as the new tree, reverting commit 1462305 (preserve_fields.py, channels_merge_report.json, merge_by_game_id in collect scripts, fixtures.json 75/75). af08a3cf carried that; news merge d79996f inherited it.",
    }
    restore_scripts(report)
    merge_fixtures(report)
    restore_merge_report(report)
    fix_workflows(report)
    up = json.loads(Path("docs/data/fixtures_upcoming.json").read_text(encoding="utf-8"))
    up_rows = up.get("matches") or []
    report["fixtures_upcoming"] = {"matches": len(up_rows), "with_channel": clean_channels(up_rows)}
    for f in (".github/workflows/restore-1218.yml", ".github/workflows/restore_1218_runner.py"):
        pp = Path(f)
        if pp.exists():
            pp.unlink()
    Path("docs/data/restore_1218_report.json").write_text(json.dumps(report, ensure_ascii=False, indent=2) + "\n", encoding="utf-8")
    print(json.dumps(report, ensure_ascii=False))


if __name__ == "__main__":
    main()
