#!/usr/bin/env python3
"""One-off repair 2026-12-18: restore channels + merge scripts; write fixed workflow copies to .github/wf_fix."""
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
WF_FIX_DIR = Path(".github/wf_fix")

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


def stats(rows):
    raw = sum(1 for r in rows if isinstance(r, dict) and filled(r.get("channel")))
    clean = sum(1 for r in rows if isinstance(r, dict) and clean_channel(r.get("channel")))
    return {"matches": len(rows), "channel_filled": raw, "channel_clean": clean}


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


def merge_doc(relpath, good_relpath, clean_src_relpath=None):
    p = Path(relpath)
    raw = p.read_text(encoding="utf-8")
    doc = json.loads(raw)
    old = json.loads(git_show(GOOD, good_relpath).decode("utf-8"))
    clean_src = None
    if clean_src_relpath:
        clean_src = json.loads(Path(clean_src_relpath).read_text(encoding="utf-8"))

    def by_id(d):
        out = {}
        for r in (d.get("matches") or []):
            if isinstance(r, dict) and r.get("game_id") is not None:
                try:
                    out[int(r["game_id"])] = r
                except Exception:
                    pass
        return out

    rows = doc.get("matches") or []
    old_by = by_id(old)
    clean_by = by_id(clean_src) if clean_src else {}
    res_before = json.dumps(doc.get("results"), ensure_ascii=False, sort_keys=True)
    before = stats(rows)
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
        if gid in THREE and clean_by:
            u = clean_by.get(gid)
            if u:
                for f in FIELDS:
                    v = u.get(f)
                    if not filled(v):
                        continue
                    if f in NAME_FIELDS and mangled(v):
                        continue
                    r[f] = v
                    forced += 1
    after = stats(rows)
    m = re.match(r"^\{\r?\n( +)\"", raw)
    indent = len(m.group(1)) if m else None
    if indent:
        out_txt = json.dumps(doc, ensure_ascii=False, indent=indent)
    else:
        out_txt = json.dumps(doc, ensure_ascii=False, separators=(",", ":"))
    if raw.endswith("\n"):
        out_txt += "\n"
    p.write_text(out_txt, encoding="utf-8")
    missing = [r.get("game_id") for r in rows if not clean_channel(r.get("channel"))]
    return {
        "path": relpath,
        "before": before,
        "after": after,
        "fields_filled": kept,
        "three_names_forced": forced,
        "missing_channel_ids": missing[:60],
        "results_count": len(doc.get("results") or []),
        "results_untouched": json.dumps(doc.get("results"), ensure_ascii=False, sort_keys=True) == res_before,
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


def write_fixed_workflows(report):
    out = {}
    new_block = "\n".join([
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
    ])
    WF_FIX_DIR.mkdir(parents=True, exist_ok=True)
    for wf in ("collect.yml", "news.yml", "enrich.yml"):
        t = Path(".github/workflows", wf).read_text(encoding="utf-8")
        ms = list(BLOCK_RE.finditer(t))
        if len(ms) != 1:
            out[wf] = "skip_matches=%d" % len(ms)
            continue
        t2 = BLOCK_RE.sub(new_block, t, count=1)
        ok = ("reset --soft" not in t2) and ("git merge" not in t2) and ("pull --rebase --autostash -X ours origin main" in t2)
        (WF_FIX_DIR / wf).write_text(t2, encoding="utf-8")
        out[wf] = "fixed_written" if ok else "fixed_written_check_failed"

    t = Path(".github/workflows/telegram.yml").read_text(encoding="utf-8")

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
    (WF_FIX_DIR / "telegram.yml").write_text(t2, encoding="utf-8")
    out["telegram.yml"] = ("fixed_written_blocks=%d" % n) if ok else "fixed_written_check_failed_blocks=%d" % n
    report["workflows_fixed_copies"] = out


def main():
    report = {
        "generated_at_utc": datetime.now(timezone.utc).strftime("%Y-%m-%dT%H:%M:%SZ"),
        "restored_from_commit": GOOD,
        "lost_in_commits": [CLOBBER, MERGE],
        "cause": "telegram.yml commit step ran git reset --soft origin/main on a stale checkout then git add -A docs/data + commit: the commit recorded the old worktree tree as the new tree, reverting commit 1462305 (preserve_fields.py, channels_merge_report.json, merge_by_game_id in collect scripts, fixtures.json 75/75, fixtures_upcoming channels). af08a3cf carried that; news merge d79996f inherited it.",
    }
    restore_scripts(report)
    report["fixtures"] = merge_doc("docs/data/fixtures.json", "docs/data/fixtures.json", "docs/data/fixtures_upcoming.json")
    report["fixtures_upcoming"] = merge_doc("docs/data/fixtures_upcoming.json", "docs/data/fixtures_upcoming.json")
    restore_merge_report(report)
    write_fixed_workflows(report)
    Path("docs/data/restore_1218_report.json").write_text(json.dumps(report, ensure_ascii=False, indent=2) + "\n", encoding="utf-8")
    selfp = Path("scripts/_restore_1218.py")
    if selfp.exists():
        selfp.unlink()
    print(json.dumps(report, ensure_ascii=False))


if __name__ == "__main__":
    main()
