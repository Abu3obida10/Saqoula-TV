#!/usr/bin/env python3
# -*- coding: utf-8 -*-
"""تدقيق روابط طبقة بيانات Saqoula-TV (docs/data/*.json) — يفحص كل رابط
(شعارات · صور لاعبين · فيديوهات أهداف · ملخصات يوتيوب · أخبار) ويحذف/يصفّر
اللي بيرجع 404/410/403/401/451 أو مش موجود، ويكتب تقرير بالأرقام.

الاستخدام:
  python3 scripts/link_audit.py [--dry] [--workers 24]
"""
from __future__ import annotations

import argparse
import concurrent.futures as futures
import datetime as dt
import glob
import json
import os
import re
import ssl
import sys
import time
import urllib.error
import urllib.request

ROOT = os.path.abspath(os.path.join(os.path.dirname(__file__), ".."))
DATA = os.path.join(ROOT, "docs", "data")

# الملفات اللي التطبيق بيقراها فعلاً (RemoteData + شاشات الشعارات/الصور/الأهداف/الأخبار)
DATA_FILES = [
    "clubs.json", "teams_rich.json", "fixtures.json", "fixtures_upcoming.json",
    "news.json", "news_by_team.json", "news_telegram.json", "news_x.json",
    "goal_clips.json", "goal_clips_by_match.json", "goals_telegram.json", "goals_x.json",
    "player_images.json", "players_rich.json", "lineups.json", "lineups_telegram.json",
    "waaz.json", "match_center.json", "results_details.json", "results_recent.json",
    "match_previews.json", "match_stats.json", "game_details.json", "officials.json",
    "h2h.json", "standings.json", "channels_ui.json", "livefeed_channels.json",
    "team_ahly.json", "team_madrid.json", "team_united.json",
]

URL_RE = re.compile(r"^https?://", re.I)
UA = ("Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 "
      "(KHTML, like Gecko) Chrome/131.0.0.0 Safari/537.36")
CTX = ssl.create_default_context()
CTX.check_hostname = False
CTX.verify_mode = ssl.CERT_NONE

YOUTUBE_HOSTS = ("youtube.com", "www.youtube.com", "youtu.be", "m.youtube.com")


def _request(url: str, method: str = "GET", timeout: int = 12):
    headers = {
        "User-Agent": UA,
        "Accept": "*/*",
        "Accept-Language": "ar,en;q=0.8",
    }
    req = urllib.request.Request(url, method=method, headers=headers)
    if method == "GET":
        req.add_header("Range", "bytes=0-2047")
    return urllib.request.urlopen(req, timeout=timeout, context=CTX)


def _youtube_status(url: str) -> int:
    oembed = "https://www.youtube.com/oembed?format=json&url=" + urllib.parse.quote(url, safe="")
    try:
        with _request(oembed, "GET", 10) as r:
            return int(getattr(r, "status", 200))
    except urllib.error.HTTPError as e:
        return int(e.code)
    except Exception:
        return 0


def check_url(url: str):
    """يرجع (kind, status): kind in ok|dead|unreachable"""
    u = url.strip()
    if not URL_RE.match(u):
        return ("ok", 0)
    host = re.sub(r"^https?://", "", u).split("/")[0].lower()
    if host in YOUTUBE_HOSTS:
        code = _youtube_status(u)
        if 200 <= code < 400:
            return ("ok", code)
        if code in (400, 401, 403, 404, 410, 451):
            return ("dead", code)
        if code == 0:
            return ("unreachable", 0)
        return ("dead", code)
    # HEAD الأول ثم GET مع Range
    try:
        with _request(u, "HEAD", 10) as r:
            code = int(getattr(r, "status", 200))
            if 200 <= code < 400:
                return ("ok", code)
    except urllib.error.HTTPError as e:
        code = int(e.code)
        if code in (405, 501, 400):
            pass
        elif code in (404, 410, 451):
            return ("dead", code)
    except Exception:
        code = 0
    # GET (بعض السيرفرات بترفض HEAD أو بتحتاج Range)
    try:
        with _request(u, "GET", 12) as r:
            code = int(getattr(r, "status", 200))
            return ("ok" if 200 <= code < 400 else "dead", code)
    except urllib.error.HTTPError as e:
        code = int(e.code)
        if code in (404, 410, 451, 403, 401):
            return ("dead", code)
        if code == 429:
            time.sleep(1.0)
            try:
                with _request(u, "GET", 12) as r:
                    return ("ok" if 200 <= int(getattr(r, "status", 200)) < 400 else "dead", int(getattr(r, "status", 200)))
            except urllib.error.HTTPError as e2:
                return ("dead" if int(e2.code) in (404, 410, 403, 429, 451) else "unreachable", int(e2.code))
            except Exception:
                return ("unreachable", 429)
        if 500 <= code < 600:
            return ("unreachable", code)
        return ("dead", code)
    except Exception:
        return ("unreachable", code or 0)


def collect_urls(obj, out):
    if isinstance(obj, dict):
        for v in obj.values():
            collect_urls(v, out)
    elif isinstance(obj, list):
        for v in obj:
            collect_urls(v, out)
    elif isinstance(obj, str) and URL_RE.match(obj.strip()):
        out.add(obj.strip())


def prune(obj, dead):
    """يشيل أي قيمة نصية رابطها ميت — من القواميس (المفتاح) ومن القوائم (العنصر)."""
    removed = 0
    if isinstance(obj, dict):
        out = {}
        for k, v in obj.items():
            if isinstance(v, str) and v.strip() in dead:
                removed += 1
                continue
            nv, r = prune(v, dead)
            removed += r
            out[k] = nv
        return out, removed
    if isinstance(obj, list):
        out = []
        for v in obj:
            if isinstance(v, str) and v.strip() in dead:
                removed += 1
                continue
            nv, r = prune(v, dead)
            removed += r
            if nv == {}:
                continue
            out.append(nv)
        return out, removed
    return obj, 0


def main():
    ap = argparse.ArgumentParser()
    ap.add_argument("--dry", action="store_true")
    ap.add_argument("--workers", type=int, default=24)
    ap.add_argument("--only", default="")
    args = ap.parse_args()

    names = []
    for name in DATA_FILES:
        p = os.path.join(DATA, name)
        if os.path.isfile(p):
            names.append(name)
    if args.only:
        names = [os.path.basename(x) for x in args.only.split(",")]

    docs = {}
    all_urls = set()
    for name in names:
        try:
            with open(os.path.join(DATA, name), encoding="utf-8") as f:
                docs[name] = json.load(f)
            collect_urls(docs[name], all_urls)
        except Exception as e:
            print("skip", name, e)

    urls = sorted(all_urls)
    print(f"files={len(docs)} unique_urls={len(urls)}", flush=True)

    results = {}
    with futures.ThreadPoolExecutor(max_workers=args.workers) as ex:
        futs = {ex.submit(check_url, u): u for u in urls}
        done = 0
        for fut in futures.as_completed(futs):
            u = futs[fut]
            try:
                results[u] = fut.result()
            except Exception:
                results[u] = ("unreachable", 0)
            done += 1
            if done % 200 == 0:
                print(f"checked {done}/{len(urls)}", flush=True)

    dead = {u for u, (k, _) in results.items() if k == "dead"}
    unreachable = [u for u, (k, _) in results.items() if k == "unreachable"]
    print(f"ok={sum(1 for k,_ in results.values() if k=='ok')} dead={len(dead)} unreachable={len(unreachable)}", flush=True)

    report = {
        "ran_at": dt.datetime.now(dt.timezone.utc).strftime("%Y-%m-%dT%H:%M:%SZ"),
        "files": {},
        "checked": len(urls),
        "ok": sum(1 for k, _ in results.values() if k == "ok"),
        "dead": len(dead),
        "unreachable": len(unreachable),
        "removed_total": 0,
        "dead_links": [],
    }
    per_file = {}
    removed_total = 0
    for name, doc in docs.items():
        before_urls = set()
        collect_urls(doc, before_urls)
        f_dead = [u for u in before_urls if u in dead]
        if args.dry or not f_dead:
            removed = 0
            if f_dead and not args.dry:
                pass
        if f_dead and not args.dry:
            new_doc, removed = prune(doc, dead)
            if removed:
                tmp = os.path.join(DATA, name + ".tmp")
                with open(tmp, "w", encoding="utf-8") as f:
                    json.dump(new_doc, f, ensure_ascii=False, separators=(",", ":"))
                os.replace(tmp, os.path.join(DATA, name))
        else:
            removed = len(f_dead) if args.dry else 0
        removed_total += removed
        per_file[name] = {
            "urls": len(before_urls),
            "dead": len(f_dead),
            "removed": removed if not args.dry else 0,
            "would_remove": len(f_dead) if args.dry else 0,
        }
    report["files"] = per_file
    report["removed_total"] = removed_total
    report["dead_links"] = [
        {"url": u, "status": results[u][1]}
        for u in sorted(dead)[:500]
    ]
    if not args.dry:
        # التقرير نفسه مش من ضمن الملفات المفحوصة
        with open(os.path.join(DATA, "link_audit_report.json"), "w", encoding="utf-8") as f:
            json.dump(report, f, ensure_ascii=False, separators=(",", ":"))
    print("SUMMARY", json.dumps({k: report[k] for k in ("checked", "ok", "dead", "unreachable", "removed_total")}, ensure_ascii=False), flush=True)
    for name, st in sorted(per_file.items(), key=lambda kv: -kv[1]["dead"]):
        if st["dead"]:
            print("  ", name, st, flush=True)


if __name__ == "__main__":
    import urllib.parse  # noqa: E402  (used in _youtube_status)
    main()
