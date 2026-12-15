#!/usr/bin/env python3
"""فحص صحة كل روابط المحتوى في التطبيق + تنضيف الميت.

بيقرا ويكتب:
- docs/data/reciters.json      : القراء ورواياتهم (server + أرقام السور) — روابط السور
                                 هي `{server}/{n:03d}.mp3`
- docs/data/radios.json        : الإذاعات (163)
- docs/data/waaz.json          : قسم الوعظ (بيتحدّث من scripts/filter_religious.py)
- app/src/main/assets/ebtihalat.json : الابتهالات (روابط archive.org كاملة)
- app/src/main/assets/ibtihalat.json : الابتهالات (اسم الملف جوه الـitem — الرابط بيتبني)
- docs/data/sources.json       : صفحات المصادر (مش صوت) — بتتفحص للعلم بس، مش بتتعدل

التصنيف: ok / slow (>3 ثواني) / dead (4xx-5xx / مهلة / فشل اتصال) / ad (صفحة HTML أو
محتوى مش صوت). المهلة 8 ثواني والأداة بتجرب HEAD-less GET بـRange صغير.

التنضيف: ok يفضل، slow يروح آخر القائمة، dead و ad بيتشالوا خالص. أسماء القراء
والمنشدين نفسهم مش بيتشالوا — بس الروابط/السور الميتة.

لو مصدر نزل تحت 50% صحة: بيجيب بديل مجاني (mp3quran API للقراء والإذاعات،
وarchive.org metadata للابتهالات) ويحط الجديد مكان الميت.

بيكتب docs/data/audio_health.json (الأرقام + التاريخ) وبيحدّثه بـ
عدّاد المحتوى اللي scripts/filter_religious.py شاله.

التشغيل: python scripts/audio_health_scan.py
         python scripts/audio_health_scan.py --offline   (اختبار بدون نت)
"""

from __future__ import annotations

import argparse
import json
import os
import socket
import ssl
import sys
import time
import urllib.error
import urllib.parse
import urllib.request
from concurrent.futures import ThreadPoolExecutor, as_completed
from pathlib import Path

UA = "SaqoulaTV-audio-health/1.0 (+github.com/Abu3obida10/Saqoula-TV)"
TIMEOUT = 8.0
SLOW_MS = 3000
WORKERS = 32
BUDGET_S = float(os.environ.get("SCAN_BUDGET_S", "3000"))  # سقف زمن الفحص كله
MP3QURAN_API = "https://mp3quran.net/api/v3"
ARCHIVE_META = "https://archive.org/metadata/"
ARCHIVE_SEARCH = "https://archive.org/advancedsearch.php"
AUDIO_EXT = (".mp3", ".m4a", ".aac", ".ogg", ".opus", ".m3u8", ".mp4", ".wav", ".flac")
AUDIO_TYPES = (
    "audio/",
    "application/ogg",
    "application/octet-stream",
    "application/vnd.apple.mpegurl",
    "application/x-mpegurl",
    "video/mp2t",
)

START = time.monotonic()


def elapsed() -> float:
    return time.monotonic() - START


def budget_left() -> bool:
    return elapsed() < BUDGET_S


# ---------------------------------------------------------------- probing


def _request(url: str, with_range: bool):
    headers = {"User-Agent": UA, "Accept": "*/*"}
    if with_range:
        headers["Range"] = "bytes=0-2047"
    return urllib.request.Request(url, headers=headers, method="GET")


def probe(url: str, timeout: float = TIMEOUT) -> dict:
    """يفحص رابط واحد ويرجّع {cls, code, ctype, ms, final, error}."""
    started = time.monotonic()
    result = {"url": url, "cls": "dead", "code": None, "ctype": "", "ms": 0, "final": url, "error": None}
    try:
        with urllib.request.urlopen(_request(url, True), timeout=timeout) as response:
            code = response.status
            ctype = (response.headers.get("Content-Type") or "").split(";")[0].strip().lower()
            try:
                head = response.read(2048)
            except Exception:  # noqa: BLE001
                head = b""
            final = response.geturl()
    except urllib.error.HTTPError as error:
        if error.code in (403, 405, 416, 501):
            # بعض السيرفرات بترفض Range أو HEAD — بنجرب GET عادي مرة واحدة.
            try:
                with urllib.request.urlopen(_request(url, False), timeout=timeout) as response:
                    code = response.status
                    ctype = (response.headers.get("Content-Type") or "").split(";")[0].strip().lower()
                    try:
                        head = response.read(2048)
                    except Exception:  # noqa: BLE001
                        head = b""
                    final = response.geturl()
            except Exception as second:  # noqa: BLE001
                result.update(code=error.code, ms=int((time.monotonic() - started) * 1000),
                              error=type(second).__name__)
                return result
        else:
            result.update(code=error.code, ms=int((time.monotonic() - started) * 1000),
                          error=f"HTTP{error.code}")
            return result
    except urllib.error.URLError as error:
        result.update(ms=int((time.monotonic() - started) * 1000),
                      error=type(getattr(error, "reason", error)).__name__)
        return result
    except (socket.timeout, TimeoutError):
        result.update(ms=int((time.monotonic() - started) * 1000), error="timeout")
        return result
    except ssl.SSLError:
        result.update(ms=int((time.monotonic() - started) * 1000), error="ssl")
        return result
    except Exception as error:  # noqa: BLE001
        result.update(ms=int((time.monotonic() - started) * 1000), error=type(error).__name__)
        return result

    ms = int((time.monotonic() - started) * 1000)
    result.update(code=code, ctype=ctype, ms=ms, final=final)
    if code not in (200, 206):
        return result

    low = head.lstrip()[:512].lower()
    looks_html = ctype.startswith("text/") or low.startswith(b"<!doctype") or low.startswith(b"<html")
    is_audio = (
        any(ctype.startswith(part) for part in AUDIO_TYPES)
        or url.split("?")[0].lower().endswith(AUDIO_EXT)
        or low.startswith(b"ID3")
        or (len(head) > 1 and head[0] == 0xFF and (head[1] & 0xE0) == 0xE0)
    )
    if looks_html or not is_audio:
        result["cls"] = "ad"
        return result
    result["cls"] = "ok" if ms <= SLOW_MS else "slow"
    return result


def probe_many(urls: list[str], workers: int = WORKERS, deadline_soft: bool = True) -> dict[str, dict]:
    out: dict[str, dict] = {}
    if not urls:
        return out
    with ThreadPoolExecutor(max_workers=workers) as pool:
        futures = {}
        for url in urls:
            if deadline_soft and not budget_left():
                break
            futures[pool.submit(probe, url)] = url
        for future in as_completed(futures):
            try:
                res = future.result()
            except Exception as error:  # noqa: BLE001
                res = {"url": futures[future], "cls": "dead", "code": None, "ctype": "", "ms": 0,
                       "final": futures[future], "error": type(error).__name__}
            out[res["url"]] = res
    return out


# ---------------------------------------------------------------- helpers


def read_json(path: Path):
    with path.open(encoding="utf-8") as handle:
        return json.load(handle)


def write_json(path: Path, payload, compact: bool = True) -> bool:
    text = json.dumps(payload, ensure_ascii=False, indent=None if compact else 1,
                      separators=(",", ":") if compact else None)
    if not compact:
        text += "\n"
    else:
        text += "\n"
    if path.exists() and path.read_text(encoding="utf-8") == text:
        return False
    path.parent.mkdir(parents=True, exist_ok=True)
    path.write_text(text, encoding="utf-8")
    return True


def surah_url(server: str, number: int) -> str:
    return f"{server.rstrip('/')}/{int(number):03d}.mp3"


def archive_url(item: str, filename: str) -> str:
    return f"https://archive.org/download/{item}/{urllib.parse.quote(filename)}"


def log(message: str) -> None:
    print(message, flush=True)


def summarize(rows: list[dict], before: int) -> dict:
    counts = {"ok": 0, "slow": 0, "dead": 0, "ad": 0, "untested": 0}
    for row in rows:
        counts[row["cls"]] = counts.get(row["cls"], 0) + 1
    alive = counts["ok"] + counts["slow"]
    health = round(100.0 * alive / before, 1) if before else 0.0
    return {
        "links_before": before,
        "ok": counts["ok"],
        "slow": counts["slow"],
        "dead": counts["dead"],
        "ad": counts["ad"],
        "untested": counts["untested"],
        "health_pct": health,
        "degraded": health < 50.0,
    }


# ---------------------------------------------------------------- reciters


def fetch_mp3quran_json(path: str):
    request = urllib.request.Request(f"{MP3QURAN_API}/{path}", headers={"User-Agent": UA})
    with urllib.request.urlopen(request, timeout=30) as response:
        return json.loads(response.read().decode("utf-8-sig"))


def reciters_api_servers() -> dict:
    """{id: {moshaf_name: server}} من mp3quran — عشان نلاقي بديل لما السيرفر يموت."""
    try:
        data = fetch_mp3quran_json("reciters?language=ar")
    except Exception as error:  # noqa: BLE001
        log(f"  mp3quran reciters api: {type(error).__name__}")
        return {}
    servers = {}
    for item in data.get("reciters", []):
        by_name = {}
        for moshaf in item.get("moshaf") or []:
            name = (moshaf.get("name") or "").strip()
            server = (moshaf.get("server") or "").strip().rstrip("/")
            if name and server:
                by_name[name] = server
        if by_name:
            servers[str(item.get("id"))] = {"name": (item.get("name") or "").strip(), "servers": by_name}
    return servers


def scan_reciters(root: Path, offline: bool, report: dict) -> None:
    path = root / "docs/data/reciters.json"
    if not path.exists():
        report["reciters"] = {"error": "missing"}
        return
    payload = read_json(path)
    reciters = payload.get("reciters") or []
    reciters_before = len(reciters)
    moshafs = [(ri, mi, moshaf) for ri, reciter in enumerate(reciters)
               for mi, moshaf in enumerate(reciter.get("moshaf") or [])]

    def surahs_of(moshaf: dict) -> list[int]:
        listed = moshaf.get("surahs")
        return [int(n) for n in listed] if listed else list(range(1, 115))

    before = sum(len(surahs_of(m)) for _, _, m in moshafs)
    log(f"reciters: {len(reciters)} قارئ / {len(moshafs)} رواية / {before} رابط سورة")

    results: dict[str, dict] = {}
    # المرحلة 1: عيّنة واحدة من كل رواية — الرواية الميتة بتتكشف بسرعة
    samples = {f"{ri}:{mi}": surah_url(m["server"], surahs_of(m)[0]) for ri, mi, m in moshafs}
    if offline:
        alive_keys = set(samples)
        results.update({url: {"url": url, "cls": "ok", "code": 200, "ctype": "audio/mpeg", "ms": 120,
                              "final": url, "error": None} for url in samples.values()})
    else:
        first = probe_many(list(samples.values()))
        results.update(first)
        alive_keys = {key for key, url in samples.items() if first.get(url, {}).get("cls") in ("ok", "slow")}
        # الرواية اللي عيّنتها ميتة: بنجرب اتنين كمان قبل ما نحكم عليها
        retry_tasks = {}
        for key, url in samples.items():
            if key in alive_keys:
                continue
            ri, mi = (int(part) for part in key.split(":"))
            surahs = surahs_of(moshafs[ri][2])
            for number in surahs[1:3]:
                retry_tasks[f"{key}:{number}"] = surah_url(moshafs[ri][2]["server"], number)
        if retry_tasks:
            results.update(probe_many(list(retry_tasks.values())))
            for key_url, row in results.items():
                if row["cls"] in ("ok", "slow") and key_url in retry_tasks.values():
                    key = next(k for k, v in retry_tasks.items() if v == key_url)
                    alive_keys.add(key.split(":")[0] + ":" + key.split(":")[1])
    log(f"  روايات شغالة: {len(alive_keys)} من {len(moshafs)}")

    # المرحلة 2: باقي سور الروايات الشغالة
    pending = []
    for ri, mi, moshaf in moshafs:
        if f"{ri}:{mi}" not in alive_keys:
            continue
        for number in surahs_of(moshaf):
            url = surah_url(moshaf["server"], number)
            if url in results:
                continue
            pending.append(url)
    if offline:
        results.update({url: {"url": url, "cls": "ok", "code": 200, "ctype": "audio/mpeg", "ms": 120,
                              "final": url, "error": None} for url in pending})
    else:
        log(f"  فحص {len(pending)} رابط سورة كمان…")
        results.update(probe_many(pending))
    if not budget_left():
        log("  ⚠️ خلص سقف الوقت — اللي ما اتفحصش بيتحسب untested")

    # البدائل: رواية ميتة خالص → نشوف mp3quran تاني بنفس القارئ والرواية
    api = {} if offline else reciters_api_servers()
    replacements = []
    if api:
        for ri, reciter in enumerate(reciters):
            api_row = api.get(str(reciter.get("id")))
            if not api_row:
                continue
            for moshaf in reciter.get("moshaf") or []:
                surahs = surahs_of(moshaf)
                alive = [n for n in surahs if results.get(surah_url(moshaf["server"], n), {}).get("cls")
                         in ("ok", "slow")]
                if alive or f"{ri}:{reciter.get('moshaf', []).index(moshaf)}" not in alive_keys:
                    continue
                new_server = api_row["servers"].get((moshaf.get("name") or "").strip())
                if not new_server or new_server == moshaf["server"]:
                    continue
                test_url = surah_url(new_server, surahs[0])
                row = probe(test_url)
                if row["cls"] in ("ok", "slow"):
                    moshaf["server"] = new_server
                    results[test_url] = row
                    replacements.append({"kind": "reciter_server", "reciter": reciter.get("name"),
                                         "moshaf": moshaf.get("name"), "new": new_server})
                    log(f"  بديل: {reciter.get('name')} → {new_server}")

    # التنضيف
    links = []
    per_moshaf = {}
    for ri, mi, moshaf in moshafs:
        rows = [(n, results.get(surah_url(moshaf["server"], n))) for n in surahs_of(moshaf)]
        links.extend(row for _, row in rows if row)
        per_moshaf[(ri, mi)] = rows

    kept_reciters = 0
    kept_moshafs = 0
    for ri, reciter in enumerate(reciters):
        new_moshafs = []
        for mi, moshaf in enumerate(reciter.get("moshaf") or []):
            rows = per_moshaf.get((ri, mi), [])
            ok_nums = [n for n, row in rows if row and row["cls"] == "ok"]
            slow_nums = [n for n, row in rows if row and row["cls"] == "slow"]
            untested = [n for n, row in rows if not row]
            keep_nums = ok_nums + slow_nums + untested
            if not keep_nums:
                continue
            ordered = ok_nums + untested + slow_nums
            entry = {"name": moshaf.get("name") or ""}
            entry["server"] = moshaf["server"]
            if ordered != list(range(1, 115)):
                entry["surahs"] = ordered
            new_moshafs.append(entry)
            kept_moshafs += 1
        if new_moshafs:
            kept_reciters += 1
            reciter["moshaf"] = new_moshafs
    reciters = [reciter for reciter in reciters if reciter.get("moshaf")]

    payload["reciters"] = reciters
    write_json(path, payload)

    stats = summarize([row for row in links if row], before)
    stats.update(reciters_before=reciters_before, moshaf_before=len(moshafs),
                 reciters_after=kept_reciters, moshaf_after=kept_moshafs,
                 links_after=sum(len(m.get("surahs") or range(1, 115)) for reciter in reciters
                                 for m in reciter.get("moshaf") or []),
                 replacement_count=len(replacements), replacements=replacements[:20])
    report["reciters"] = stats
    log(f"  بعد التنضيف: {kept_reciters} قارئ / {kept_moshafs} رواية — صحة {stats['health_pct']}%")


# ---------------------------------------------------------------- radios


def scan_radios(root: Path, offline: bool, report: dict) -> None:
    path = root / "docs/data/radios.json"
    if not path.exists():
        report["radios"] = {"error": "missing"}
        return
    payload = read_json(path)
    radios = payload.get("radios") or []
    before = len(radios)
    log(f"radios: {before} إذاعة")
    if offline:
        results = {row["url"]: {"url": row["url"], "cls": "ok", "code": 200, "ctype": "audio/mpeg",
                                "ms": 100, "final": row["url"], "error": None} for row in radios}
    else:
        results = probe_many([row["url"] for row in radios], workers=16)

    # بدائل للإذاعات الميتة من mp3quran (نفس الاسم أو نفس الـid)
    replacements = []
    expected = {"ok": 0, "slow": 0, "dead": 0, "ad": 0, "untested": 0}
    for row in radios:
        expected[results.get(row["url"], {}).get("cls", "untested")] += 1
    health = 100.0 * (expected["ok"] + expected["slow"]) / before if before else 0
    if not offline and health < 50:
        try:
            data = fetch_mp3quran_json("radios?language=ar")
            api_rows = {str(item.get("id")): item for item in (data.get("radios") or [])}
            for row in radios:
                if results.get(row["url"], {}).get("cls") in ("ok", "slow"):
                    continue
                candidate = api_rows.get(str(row.get("id")))
                new_url = (candidate or {}).get("url") or ""
                if not new_url or new_url == row["url"]:
                    continue
                probe_row = probe(new_url)
                if probe_row["cls"] in ("ok", "slow"):
                    results[new_url] = probe_row
                    replacements.append({"radio": row.get("name"), "new": new_url})
                    row["url"] = new_url
                    log(f"  بديل إذاعة: {row.get('name')} → {new_url}")
        except Exception as error:  # noqa: BLE001
            log(f"  mp3quran radios api: {type(error).__name__}")

    kept = []
    for row in radios:
        row_result = results.get(row["url"])
        cls = row_result["cls"] if row_result else "untested"
        if cls in ("dead", "ad"):
            continue
        kept.append((0 if cls == "ok" else 1, row))
    kept.sort(key=lambda pair: pair[0])
    payload["radios"] = [row for _, row in kept]
    payload["kept"] = len(payload["radios"])
    payload["tested"] = before
    write_json(path, payload)

    stats = summarize([results[row["url"]] for row in radios if row["url"] in results], before)
    stats.update(radios_before=before, radios_after=len(payload["radios"]),
                 links_after=len(payload["radios"]), replacement_count=len(replacements),
                 replacements=replacements[:20])
    report["radios"] = stats
    log(f"  بعد التنضيف: {len(payload['radios'])} إذاعة — صحة {stats['health_pct']}%")


# ---------------------------------------------------------------- ibtihalat assets


def scan_ibtihalat_assets(root: Path, offline: bool, report: dict) -> None:
    ebtihalat_path = root / "app/src/main/assets/ebtihalat.json"
    ibtihalat_path = root / "app/src/main/assets/ibtihalat.json"

    rows: list[dict] = []
    before = 0

    ebtihalat = read_json(ebtihalat_path) if ebtihalat_path.exists() else None
    if ebtihalat:
        tracks = ebtihalat.get("tracks") or []
        before += len(tracks)
        rows.append({"file": "ebtihalat", "payload": ebtihalat, "items": tracks,
                     "url": lambda track: track.get("url") or ""})
    ibtihalat = read_json(ibtihalat_path) if ibtihalat_path.exists() else None
    if ibtihalat:
        for sheikh in ibtihalat.get("sheikhs") or []:
            tracks = sheikh.get("tracks") or []
            before += len(tracks)
            rows.append({"file": "ibtihalat", "payload": ibtihalat, "sheikh": sheikh, "items": tracks,
                         "url": lambda track, item=sheikh.get("item") or "": archive_url(
                             track.get("item") or item, track.get("file") or "")})
    if not rows:
        report["ibtihalat_assets"] = {"error": "missing"}
        return
    tracks_before = before
    log(f"ibtihalat: {before} توشيح/ابتهال")

    results: dict[str, dict] = {}
    urls = []
    for group in rows:
        for item in group["items"]:
            url = group["url"](item)
            if url and url not in urls:
                urls.append(url)
    if offline:
        results.update({url: {"url": url, "cls": "ok", "code": 200, "ctype": "audio/mpeg", "ms": 100,
                              "final": url, "error": None} for url in urls})
    else:
        results = probe_many(urls, workers=10)

    # بدائل archive.org: لو الملف مش موجود في الـitem بندوّر على أقرب اسم فيه
    replacements = []
    dead_urls = [url for url in urls if results.get(url, {}).get("cls") in ("dead", "ad")]
    if dead_urls and not offline:
        items = {}
        for group in rows:
            if group["file"] == "ibtihalat":
                items[group["sheikh"].get("item") or ""] = group["sheikh"]
        for item_name, sheikh in items.items():
            if not item_name:
                continue
            files = archive_item_files(item_name)
            if not files:
                continue
            for track in sheikh.get("tracks") or []:
                url = archive_url(track.get("item") or item_name, track.get("file") or "")
                if results.get(url, {}).get("cls") not in ("dead", "ad"):
                    continue
                match = best_file_match(track.get("title") or "", files)
                if not match:
                    continue
                new_url = archive_url(item_name, match)
                probe_row = probe(new_url)
                if probe_row["cls"] in ("ok", "slow"):
                    track["file"] = match
                    track.pop("item", None)
                    results[new_url] = probe_row
                    replacements.append({"title": track.get("title"), "new": match})
                    log(f"  بديل ابتهال: {track.get('title')} → {match}")

    def classify(url: str) -> str:
        return results.get(url, {}).get("cls", "untested")

    if ebtihalat:
        tracks = ebtihalat.get("tracks") or []
        kept = [track for track in tracks if classify(track.get("url") or "") not in ("dead", "ad")]
        kept.sort(key=lambda track: 1 if classify(track.get("url") or "") == "slow" else 0)
        ebtihalat["tracks"] = kept
        ebtihalat["count"] = len(kept)
        write_json(ebtihalat_path, ebtihalat, compact=False)
    if ibtihalat:
        kept_sheikhs = []
        for sheikh in ibtihalat.get("sheikhs") or []:
            kept = [track for track in sheikh.get("tracks") or []
                    if classify(archive_url(track.get("item") or sheikh.get("item") or "",
                                            track.get("file") or "")) not in ("dead", "ad")]
            kept.sort(key=lambda track: 1 if classify(archive_url(
                track.get("item") or sheikh.get("item") or "", track.get("file") or "")) == "slow" else 0)
            sheikh["tracks"] = kept
            if kept:
                kept_sheikhs.append(sheikh)
        ibtihalat["sheikhs"] = kept_sheikhs
        write_json(ibtihalat_path, ibtihalat, compact=False)

    links = [results[url] for url in urls if url in results]
    stats = summarize(links, len(urls))
    after = (len(ebtihalat.get("tracks") or []) if ebtihalat else 0) + (
        sum(len(sheikh.get("tracks") or []) for sheikh in (ibtihalat or {}).get("sheikhs") or []))
    stats.update(tracks_before=tracks_before, tracks_after=after, links_after=len(links),
                 replacement_count=len(replacements), replacements=replacements[:20])
    report["ibtihalat_assets"] = stats
    log(f"  بعد التنضيف: {after} توشيح/ابتهال — صحة {stats['health_pct']}%")


def archive_item_files(item: str) -> list[str]:
    try:
        request = urllib.request.Request(f"{ARCHIVE_META}{urllib.parse.quote(item)}",
                                         headers={"User-Agent": UA})
        with urllib.request.urlopen(request, timeout=30) as response:
            data = json.loads(response.read().decode("utf-8", "replace"))
    except Exception as error:  # noqa: BLE001
        log(f"  archive metadata {item}: {type(error).__name__}")
        return []
    files = []
    for entry in data.get("files") or []:
        name = entry.get("name") or ""
        if name.lower().endswith(AUDIO_EXT) and (entry.get("size") or "0") != "0":
            files.append(name)
    return files


def normalize(text: str) -> str:
    text = text.lower()
    for char in "أإآ ىءـ":
        text = text.replace(char, "" if char not in "أإآىءـ" else "ا")
    for char in "-_()[]":
        text = text.replace(char, " ")
    return " ".join(text.split())


def best_file_match(title: str, files: list[str]) -> str | None:
    wanted = normalize(title)
    if not wanted:
        return None
    best = None
    best_score = 0
    for name in files:
        candidate = normalize(Path(name).stem)
        score = 0
        if wanted and wanted in candidate:
            score = len(wanted)
        elif candidate and candidate in wanted:
            score = len(candidate)
        else:
            words = set(wanted.split())
            score = sum(1 for word in words if word and word in candidate)
        if score > best_score:
            best, best_score = name, score
    return best if best_score >= 3 else None


# ---------------------------------------------------------------- waaz


def scan_waaz(root: Path, offline: bool, report: dict) -> None:
    path = root / "docs/data/waaz.json"
    if not path.exists():
        report["waaz"] = {"error": "missing"}
        return
    payload = read_json(path)
    lectures = [(scholar, lecture) for scholar in payload.get("scholars") or []
                for lecture in scholar.get("lectures") or []]
    before = len(lectures)
    log(f"waaz: {before} عنصر")
    urls = [lecture.get("url") or "" for _, lecture in lectures]
    urls = [url for url in dict.fromkeys(urls) if url]
    if offline:
        results = {url: {"url": url, "cls": "ok", "code": 200, "ctype": "audio/mpeg", "ms": 100,
                         "final": url, "error": None} for url in urls}
    else:
        results = probe_many(urls, workers=12)

    kept_scholars = []
    after = 0
    for scholar in payload.get("scholars") or []:
        kept = []
        for lecture in scholar.get("lectures") or []:
            cls = results.get(lecture.get("url") or "", {}).get("cls", "untested")
            if cls in ("dead", "ad"):
                continue
            kept.append((1 if cls == "slow" else 0, lecture))
        kept.sort(key=lambda pair: pair[0])
        scholar["lectures"] = [lecture for _, lecture in kept]
        scholar["count"] = len(scholar["lectures"])
        after += scholar["count"]
        if scholar["lectures"]:
            kept_scholars.append(scholar)
    payload["scholars"] = kept_scholars
    payload["count"] = after
    write_json(path, payload)

    stats = summarize([results[url] for url in urls if url in results], len(urls))
    stats.update(items_before=before, items_after=after, links_after=len(urls) - stats["dead"] - stats["ad"])
    report["waaz"] = stats
    log(f"  بعد التنضيف: {after} عنصر — صحة {stats['health_pct']}%")


# ---------------------------------------------------------------- sources pages


def scan_sources(root: Path, offline: bool, report: dict) -> None:
    path = root / "docs/data/sources.json"
    if not path.exists():
        report["sources"] = {"error": "missing"}
        return
    payload = read_json(path)
    rows = payload.get("sources") or []
    urls = [row.get("url") for row in rows if row.get("url")]
    log(f"sources: {len(urls)} صفحة مصدر (مش صوت — للعلم بس)")
    if offline:
        results = {url: {"url": url, "cls": "ok", "code": 200, "ctype": "text/html", "ms": 100,
                         "final": url, "error": None} for url in urls}
    else:
        results = probe_many(urls, workers=8)
    counts = {"ok": 0, "slow": 0, "dead": 0, "ad": 0, "untested": 0}
    for url in urls:
        counts[results.get(url, {}).get("cls", "untested")] += 1
    report["sources"] = {"links_before": len(urls), **counts, "links_after": len(urls),
                         "health_pct": round(100.0 * (counts["ok"] + counts["slow"]) / len(urls), 1)
                         if urls else 0.0,
                         "note": "صفحات مصادر (تيليجرام/مواقع) مش روابط صوت — مش بتتنضف"}


# ---------------------------------------------------------------- main


def main() -> int:
    parser = argparse.ArgumentParser()
    parser.add_argument("--root", default=".", help="جذر الريبو")
    parser.add_argument("--offline", action="store_true", help="اختبار بدون نت (كل حاجة ok)")
    args = parser.parse_args()
    root = Path(args.root)

    report: dict = {
        "scanned_at": time.strftime("%Y-%m-%dT%H:%M:%SZ", time.gmtime()),
        "timeout_s": int(TIMEOUT),
        "slow_ms_gt": SLOW_MS,
        "budget_s": int(BUDGET_S),
        "offline": bool(args.offline),
        "method": "GET Range: bytes=0-2047، مهلة 8 ثواني، تصنيف ok/slow/dead/ad، "
                  "slow لآخر القائمة، dead/ad بيتشالوا",
        "sources": {},
    }

    for name, function in (("waaz", scan_waaz), ("ibtihalat_assets", scan_ibtihalat_assets),
                           ("reciters", scan_reciters), ("radios", scan_radios),
                           ("sources", scan_sources)):
        try:
            function(root, args.offline, report["sources"])
        except Exception as error:  # noqa: BLE001
            log(f"{name} failed: {type(error).__name__}: {error}")
            report["sources"][name] = {"error": f"{type(error).__name__}: {error}"}

    # عدّاد المحتوى اللي scripts/filter_religious.py شاله
    filter_report = root / "docs/data/religious_filter_report.json"
    if filter_report.exists():
        try:
            report["religious_content"] = read_json(filter_report)
        except Exception as error:  # noqa: BLE001
            report["religious_content"] = {"error": type(error).__name__}

    totals = {"links_before": 0, "links_after": 0, "ok": 0, "slow": 0, "dead": 0, "ad": 0}
    for stats in report["sources"].values():
        if not isinstance(stats, dict) or "error" in stats:
            continue
        for key in totals:
            totals[key] += int(stats.get(key) or 0)
    totals["health_pct"] = round(100.0 * (totals["ok"] + totals["slow"]) / totals["links_before"], 1) \
        if totals["links_before"] else 0.0
    totals["degraded_sources"] = [name for name, stats in report["sources"].items()
                                  if isinstance(stats, dict) and stats.get("degraded")]
    report["totals"] = totals
    report["duration_s"] = int(elapsed())

    write_json(root / "docs/data/audio_health.json", report)
    log(f"audio_health.json: {totals['links_before']} رابط قبل / {totals['links_after']} بعد — "
        f"صحة {totals['health_pct']}% — {report['duration_s']}ث")
    return 0


if __name__ == "__main__":
    sys.exit(main())
