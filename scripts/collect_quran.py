#!/usr/bin/env python3
"""تجميع بيانات قسم "القرآن والإذاعات والأذكار" من مصادر عامة مجانية.

بيكتب:
- docs/data/reciters.json        : القراء ورواياتهم (اسم + سيرفر الصوت + أرقام السور المتاحة)
- docs/data/radios.json          : الإذاعات اللي رابطها رجع 200/206 وقت التجميع بس
- app/src/main/assets/suwar.json : أسماء السور الـ114
- app/src/main/assets/athkar.json : أذكار الصباح والمساء وأذكار النوم من حصن المسلم

مفيش أي مفاتيح ولا اشتراكات: mp3quran.net API v3 و hisnmuslim.com مصادر عامة.
لو مصدر وقع، الملف القديم بيفضل زي ما هو (مفيش كتابة فاضية). ولو الملفات
نفس المحتوى مش بيتعدلش، فالوركفلو مش بيعمل كوميت على الفاضي.

التشغيل: python scripts/collect_quran.py
"""

from __future__ import annotations

import json
import os
import sys
import urllib.error
import urllib.request
from concurrent.futures import ThreadPoolExecutor

API = "https://mp3quran.net/api/v3"
HISN = "https://www.hisnmuslim.com/api/ar"
UA = "SaqoulaTV/1.0 (+github.com/Abu3obida10/Saqoula-TV)"
TIMEOUT = 25

DATA_DIR = "docs/data"
ASSET_DIR = "app/src/main/assets"

# فصول حصن المسلم: 27 = أذكار الصباح والمساء، 28 = أذكار النوم
ATHKAR_CHAPTERS = (27, 28)

FULL_SURAHS = list(range(1, 115))


def get_json(url: str):
    request = urllib.request.Request(url, headers={"User-Agent": UA, "Accept": "application/json"})
    with urllib.request.urlopen(request, timeout=TIMEOUT) as response:
        return json.loads(response.read().decode("utf-8-sig"))


def url_alive(url: str) -> bool:
    """الرابط شغال لو رجع 200 أو 206. بنجرب HEAD الأول، ولو السيرفر بيرفضه بنجرب GET بجزء صغير."""
    for method in ("HEAD", "GET"):
        headers = {"User-Agent": UA, "Accept": "*/*"}
        if method == "GET":
            headers["Range"] = "bytes=0-2047"
        request = urllib.request.Request(url, headers=headers, method=method)
        try:
            with urllib.request.urlopen(request, timeout=TIMEOUT) as response:
                if response.status in (200, 206):
                    return True
        except urllib.error.HTTPError as error:
            if error.code in (200, 206):
                return True
            if method == "HEAD" and error.code in (403, 405, 501):
                continue
            return False
        except Exception:
            return False
    return False


def build_reciters() -> list:
    data = get_json(f"{API}/reciters?language=ar")
    reciters = []
    for item in data.get("reciters", []):
        moshafs = []
        for moshaf in item.get("moshaf", []):
            server = (moshaf.get("server") or "").strip().rstrip("/")
            surahs = moshaf.get("surahs")
            if surahs is None:
                surahs = [
                    int(part)
                    for part in (moshaf.get("surah_list") or "").split(",")
                    if part.strip().isdigit()
                ]
            surahs = sorted({int(number) for number in surahs if str(number).isdigit()})
            if not server or not surahs:
                continue
            entry = {"name": (moshaf.get("name") or "").strip(), "server": server}
            # الرواية اللي فيها الـ114 سورة كاملة مش محتاجة تخزن أرقامها — التطبيق بيفترضها.
            if surahs != FULL_SURAHS:
                entry["surahs"] = surahs
            moshafs.append(entry)
        name = (item.get("name") or "").strip()
        if name and moshafs:
            reciters.append({"id": item.get("id"), "name": name, "moshaf": moshafs})
    return reciters


def build_radios() -> tuple[list, int]:
    data = get_json(f"{API}/radios?language=ar")
    rows = data.get("radios", []) if isinstance(data, dict) else data
    seen = set()
    candidates = []
    for item in rows:
        url = (item.get("url") or "").strip()
        name = (item.get("name") or "").strip()
        if not url.startswith("http") or not name or url in seen:
            continue
        seen.add(url)
        candidates.append({"id": item.get("id"), "name": name, "url": url})

    tested = len(candidates)
    with ThreadPoolExecutor(max_workers=12) as pool:
        results = list(pool.map(lambda row: url_alive(row["url"]), candidates))

    kept = [row for row, ok in zip(candidates, results) if ok]
    dead = [row for row, ok in zip(candidates, results) if not ok]
    for row in dead:
        print(f"  dead radio: {row['name']} -> {row['url']}")
    return kept, tested


def build_suwar() -> list:
    data = get_json(f"{API}/suwar?language=ar")
    names = []
    for item in data.get("suwar", []):
        name = (item.get("name") or "").strip()
        if name:
            names.append(name)
    return names


def build_athkar() -> list:
    sections = []
    for chapter in ATHKAR_CHAPTERS:
        data = get_json(f"{HISN}/{chapter}.json")
        if not isinstance(data, dict) or not data:
            continue
        title = next(iter(data.keys())).strip()
        items = []
        for entry in data[title]:
            text = (entry.get("ARABIC_TEXT") or "").strip()
            if not text:
                continue
            repeat = entry.get("REPEAT")
            try:
                repeat = int(repeat)
            except (TypeError, ValueError):
                repeat = 1
            items.append({"repeat": max(1, repeat), "text": text})
        if items:
            sections.append({"title": title, "items": items})
    return sections


def write_json(path: str, payload, compact: bool = False) -> bool:
    """بيكتب الملف بس لو المحتوى اتغير، ويرجع True لو حصل تغيير."""
    if compact:
        text = json.dumps(payload, ensure_ascii=False, separators=(",", ":")) + "\n"
    else:
        text = json.dumps(payload, ensure_ascii=False, indent=1) + "\n"
    os.makedirs(os.path.dirname(path), exist_ok=True)
    if os.path.exists(path):
        with open(path, encoding="utf-8") as handle:
            if handle.read() == text:
                print(f"unchanged: {path}")
                return False
    with open(path, "w", encoding="utf-8") as handle:
        handle.write(text)
    print(f"wrote: {path} ({os.path.getsize(path)} bytes)")
    return True


def check_text() -> bool:
    """حراسة بسيطة: أي حرف لاتيني مشوّه (mojibake) في الكود أو الملفات يوقف التشغيل."""
    markers = ("Ø", "Ù", "Ã", "Â")
    bad = []
    for root, _, files in os.walk("app/src/main"):
        for name in files:
            if not name.endswith((".kt", ".json", ".xml")):
                continue
            path = os.path.join(root, name)
            with open(path, encoding="utf-8") as handle:
                for number, line in enumerate(handle, start=1):
                    if any(marker in line for marker in markers):
                        bad.append(f"{path}:{number}")
    if bad:
        print("mojibake found:")
        for entry in bad:
            print(f"  {entry}")
        return False
    print("text check: ok")
    return True


def main() -> int:
    ok = True

    try:
        reciters = build_reciters()
        if reciters:
            moshafs = sum(len(item["moshaf"]) for item in reciters)
            print(f"reciters: {len(reciters)} قارئ ({moshafs} رواية)")
            write_json(
                f"{DATA_DIR}/reciters.json",
                {"source": "mp3quran.net/api/v3/reciters", "reciters": reciters},
                compact=True,
            )
            sample = reciters[0]["moshaf"][0]
            sample_url = f"{sample['server']}/{int(sample.get('surahs', FULL_SURAHS)[0]):03d}.mp3"
            print(f"sample surah url: {sample_url} -> {url_alive(sample_url)}")
        else:
            print("reciters: فاضي — مفيش كتابة")
            ok = False
    except Exception as error:  # noqa: BLE001
        print(f"reciters failed: {error}")
        ok = False

    try:
        radios, tested = build_radios()
        print(f"radios: {len(radios)} شغال من {tested} رابط متختبر")
        keep = [{k: row[k] for k in ("id", "name", "url")} for row in radios]
        write_json(
            f"{DATA_DIR}/radios.json",
            {"source": "mp3quran.net/api/v3/radios", "tested": tested, "kept": len(keep), "radios": keep},
            compact=True,
        )
    except Exception as error:  # noqa: BLE001
        print(f"radios failed: {error}")

    try:
        names = build_suwar()
        print(f"suwar: {len(names)} سورة")
        if names:
            write_json(f"{ASSET_DIR}/suwar.json", {"source": "mp3quran.net/api/v3/suwar", "names": names})
    except Exception as error:  # noqa: BLE001
        print(f"suwar failed: {error}")

    try:
        sections = build_athkar()
        total = sum(len(section["items"]) for section in sections)
        print(f"athkar: {len(sections)} قسم / {total} ذكر")
        if sections:
            write_json(
                f"{ASSET_DIR}/athkar.json",
                {"source": "hisnmuslim.com", "sections": sections},
            )
    except Exception as error:  # noqa: BLE001
        print(f"athkar failed: {error}")

    if not check_text():
        ok = False

    return 0 if ok else 1


if __name__ == "__main__":
    sys.exit(main())
