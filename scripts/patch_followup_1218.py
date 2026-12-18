#!/usr/bin/env python3
# -*- coding: utf-8 -*-
"""باتش مؤقت: تنظيف قوائم المعلقين اللي فيها «غير مدرج» + اسم ماينز العربي."""
import pathlib


def patch_function(text: str, name: str, new_body: str) -> str:
    start = text.index(f"def {name}(")
    end = text.index("\n\n\n", start) + 3
    return text[:start] + new_body + text[end:]


CLEAN_DEDUPE = '''def _ghm_text(value) -> bool:
    return isinstance(value, str) and "غير مدرج" in value


def clean_commentators(node) -> int:
    fixed = 0
    if isinstance(node, dict):
        for key, value in list(node.items()):
            if "commentator" in str(key).lower():
                if isinstance(value, str):
                    if _ghm_text(value):
                        node[key] = None
                        fixed += 1
                elif isinstance(value, list):
                    kept = [item for item in value if not _ghm_text(item)]
                    if len(kept) != len(value):
                        fixed += len(value) - len(kept)
                        node[key] = kept if kept else None
                elif isinstance(value, dict):
                    fixed += clean_commentators(value)
            elif isinstance(value, (dict, list)):
                fixed += clean_commentators(value)
    elif isinstance(node, list):
        for item in node:
            fixed += clean_commentators(item)
    return fixed


'''

CLEAN_ESPN = '''def _clean_commentators(node) -> bool:
    changed = False

    def ghm(value) -> bool:
        return isinstance(value, str) and "غير مدرج" in value

    if isinstance(node, dict):
        for k, v in list(node.items()):
            if "commentator" in str(k).lower():
                if isinstance(v, str):
                    if ghm(v):
                        node[k] = None
                        changed = True
                elif isinstance(v, list):
                    kept = [item for item in v if not ghm(item)]
                    if len(kept) != len(v):
                        node[k] = kept if kept else None
                        changed = True
                elif isinstance(v, dict):
                    if _clean_commentators(v):
                        changed = True
            elif isinstance(v, (dict, list)):
                if _clean_commentators(v):
                    changed = True
    elif isinstance(node, list):
        for it in node:
            if _clean_commentators(it):
                changed = True
    return changed


'''


def main() -> None:
    tm = pathlib.Path("scripts/team_names.py")
    txt = tm.read_text(encoding="utf-8")
    marker = "_LOWER_TEAMS = {key.lower(): value for key, value in TEAM_NAMES_AR.items()}"
    assert marker in txt
    if '"1. FSV Mainz 05"' not in txt:
        txt = txt.replace(marker, 'TEAM_NAMES_AR.setdefault("1. FSV Mainz 05", "ماينز 05")\n' + marker, 1)
        tm.write_text(txt, encoding="utf-8")

    df = pathlib.Path("scripts/dedupe_fixtures.py")
    txt = df.read_text(encoding="utf-8")
    if "_ghm_text" not in txt:
        txt = patch_function(txt, "clean_commentators", CLEAN_DEDUPE)
        df.write_text(txt, encoding="utf-8")

    ea = pathlib.Path("scripts/espn_api.py")
    txt = ea.read_text(encoding="utf-8")
    if "def ghm(value)" not in txt:
        txt = patch_function(txt, "_clean_commentators", CLEAN_ESPN)
        ea.write_text(txt, encoding="utf-8")
    print("followup patch applied")


if __name__ == "__main__":
    main()
