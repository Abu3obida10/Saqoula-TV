#!/usr/bin/env python3
"""فلتر المحتوى الديني: قسم «الوعظ» يبقى تواشيح وابتهالات وإنشاد بس.

قرار صاحب المشروع (16 ديسمبر): «شيل أي حاجة مدح والحوارات دي كلها، أو قرآن وحديث —
عايز بس توشيح وابتهالات». فـ:

- بيتشال: أي عنصر عنوانه/وصفه فيه خطبة، درس، موعظة، وعظ، محاضرة، ندوة، حوار، تلاوة،
  سورة، قرآن، حديث، مدح، مدائح، تفسير، فتوى، سيرة، شرح… وأي عنصر مش عنوانه/نوعه
  ابتهال أو توشيح أو إنشاد (الافتراضي: يتشال).
- بيفضل: الابتهالات والتواشيح والإنشاد بس.
- القسم نفسه مش بيتشال من التطبيق: docs/data/waaz.json بيفضل بنفس بنيته
  (scholars → lectures) وبيمتلي من app/src/main/assets/ibtihalat.json +
  ebtihalat.json — يعني القسم يبقى «إنشاد وابتهالات».

بيشتغل بعد scripts/collect_worker.py (اللي بيعيد كتابة waaz.json من وركر صاحب
المشروع كل نص ساعة) عشان الفلتر يفضل ماسك. وبيعدّل docs/data/audio_health.json
ويحط فيه عدد اللي اتشال.

التشغيل: python scripts/filter_religious.py
"""

from __future__ import annotations

import json
import sys
import time
import urllib.parse
from pathlib import Path

DATA_DIR = Path("docs/data")
ASSET_DIR = Path("app/src/main/assets")
WAZ_PATH = DATA_DIR / "waaz.json"
REPORT_PATH = DATA_DIR / "religious_filter_report.json"
HEALTH_PATH = DATA_DIR / "audio_health.json"

# كلمات تمنع العنصر تمامًا (وعظ/خطب/قرآن/حديث/مدح/حوارات)
BLOCK_WORDS = (
    "خطبة", "خطب", "خطاب", "درس", "دروس", "موعظة", "مواعظ", "وعظ", "محاضرة", "محاضرات",
    "ندوة", "ندوات", "حوار", "حوارات", "تلاوة", "تلاوات", "سورة", "سور", "قرآن", "قران",
    "حديث", "أحاديث", "احاديث", "مدح", "مدائح", "تفسير", "فتوى", "فتاوى", "سيرة",
    "قصص الأنبياء", "قصص الانبياء", "شرح", "تبيان",
)

# كلمات تسمح بالعنصر (تواشيح/ابتهالات/إنشاد)
ALLOW_WORDS = (
    "ابتهال", "ابتهالات", "إبتهال", "توشيح", "تواشيح", "إنشاد", "انشاد", "نشيد",
    "أناشيد", "اناشيد", "منشد", "مديح", "تواشيح",
)

ALLOWED_KINDS = ("ابتهال", "ابتهالات", "توشيح", "تواشيح", "إنشاد", "انشاد", "نشيد")


def log(message: str) -> None:
    print(message, flush=True)


def read_json(path: Path):
    with path.open(encoding="utf-8") as handle:
        return json.load(handle)


def write_json(path: Path, payload, compact: bool = False) -> bool:
    text = json.dumps(payload, ensure_ascii=False, indent=None if compact else 1,
                      separators=(",", ":") if compact else None)
    text += "\n"
    if path.exists() and path.read_text(encoding="utf-8") == text:
        return False
    path.parent.mkdir(parents=True, exist_ok=True)
    path.write_text(text, encoding="utf-8")
    return True


def normalize(text: str) -> str:
    text = (text or "").lower()
    for source, target in (("أ", "ا"), ("إ", "ا"), ("آ", "ا"), ("ى", "ي"), ("ـ", "")):
        text = text.replace(source, target)
    return " ".join(text.split())


def classify(title: str, kind: str | None = None) -> tuple[str, str]:
    """(kept|removed, السبب) — الافتراضي إن العنصر يتشال."""
    text = normalize(title or "")
    for word in BLOCK_WORDS:
        if normalize(word) in text:
            return "removed", word
    if kind and any(allowed in (kind or "") for allowed in ALLOWED_KINDS):
        return "kept", "kind"
    for word in ALLOW_WORDS:
        if normalize(word) in text:
            return "kept", word
    return "removed", "مش إنشاد/توشيح/ابتهال"


def archive_url(item: str, filename: str) -> str:
    return f"https://archive.org/download/{item}/{urllib.parse.quote(filename)}"


def slug(text: str) -> str:
    text = normalize(text).replace("الشيخ", "").strip()
    return "-".join(part for part in text.split() if part)[:40] or "munshid"


def build_section() -> tuple[list[dict], dict]:
    """يبني scholars → lectures من الابتهالات والتواشيح (الأصول في assets)."""
    scholars: dict[str, dict] = {}
    counts = {"ibtihalat.json": 0, "ebtihalat.json": 0, "removed_by_filter": 0}
    seen_urls: set[str] = set()

    ebtihalat_path = ASSET_DIR / "ebtihalat.json"
    if ebtihalat_path.exists():
        payload = read_json(ebtihalat_path)
        for track in payload.get("tracks") or []:
            url = (track.get("url") or "").strip()
            title = (track.get("title") or "").strip()
            if not url:
                continue
            reciter = (track.get("reciter") or "منشد").strip()
            key = slug(reciter)
            row = scholars.setdefault(key, {"id": key, "name": reciter,
                                            "archive": url.split("/download/")[-1].split("/")[0],
                                            "count": 0, "lectures": []})
            if url in seen_urls:
                continue
            verdict, _ = classify(title, track.get("kind") or "ابتهال")
            if verdict != "kept":
                counts["removed_by_filter"] += 1
                continue
            seen_urls.add(url)
            row["lectures"].append({
                "id": f"{key}-{len(row['lectures']) + 1:02d}",
                "title": title or "ابتهال",
                "url": url,
                "duration_s": track.get("seconds"),
                "size_b": None,
            })
            counts["ebtihalat.json"] += 1

    ibtihalat_path = ASSET_DIR / "ibtihalat.json"
    if ibtihalat_path.exists():
        payload = read_json(ibtihalat_path)
        for sheikh in payload.get("sheikhs") or []:
            name = (sheikh.get("name") or "").strip() or "منشد"
            item = sheikh.get("item") or ""
            key = slug(name)
            row = scholars.setdefault(key, {"id": key, "name": name, "archive": item,
                                            "count": 0, "lectures": []})
            for index, track in enumerate(sheikh.get("tracks") or [], start=1):
                title = (track.get("title") or track.get("file") or "").strip()
                file_name = track.get("file") or ""
                if not file_name:
                    continue
                url = archive_url(track.get("item") or item, file_name)
                if url in seen_urls:
                    continue
                verdict, _ = classify(title, "ابتهال")
                if verdict != "kept":
                    counts["removed_by_filter"] += 1
                    continue
                seen_urls.add(url)
                row["lectures"].append({
                    "id": f"{key}-{index:02d}",
                    "title": title,
                    "url": url,
                    "duration_s": track.get("duration"),
                    "size_b": None,
                })
                counts["ibtihalat.json"] += 1

    ordered = []
    for row in scholars.values():
        row["count"] = len(row["lectures"])
        if row["lectures"]:
            ordered.append(row)
    ordered.sort(key=lambda row: -row["count"])
    return ordered, counts


def main() -> int:
    previous_report = {}
    if REPORT_PATH.exists():
        try:
            previous_report = read_json(REPORT_PATH)
        except Exception:  # noqa: BLE001
            previous_report = {}

    # 1) فلتر اللي موجود في waaz.json دلوقتي (بيتكتب من الوركر كل نص ساعة)
    removed_now = 0
    reasons: dict[str, int] = {}
    kept_now = 0
    scholars_seen: list[str] = []
    if WAZ_PATH.exists():
        try:
            payload = read_json(WAZ_PATH)
        except Exception as error:  # noqa: BLE001
            log(f"waaz.json مش مقروء: {type(error).__name__}")
            payload = None
        if isinstance(payload, dict):
            for scholar in payload.get("scholars") or []:
                name = (scholar.get("name") or "").strip()
                if name:
                    scholars_seen.append(name)
                for lecture in scholar.get("lectures") or []:
                    verdict, reason = classify(lecture.get("title") or "", lecture.get("kind"))
                    if verdict == "removed":
                        removed_now += 1
                        reasons[reason] = reasons.get(reason, 0) + 1
                    else:
                        kept_now += 1
    log(f"waaz.json: اتشال {removed_now} / فضل {kept_now}")

    # 2) القسم يتبني من الابتهالات والتواشيح
    section, counts = build_section()
    total = sum(row["count"] for row in section)
    log(f"القسم الجديد: {total} توشيح/ابتهال لـ{len(section)} منشد")

    write_json(WAZ_PATH, {
        "updated_at": time.strftime("%Y-%m-%dT%H:%M:%S%z"),
        "source": "assets:ibtihalat.json+ebtihalat.json (فلتر scripts/filter_religious.py)",
        "scholars": section,
        "count": total,
    })

    # 3) التقرير + العدّاد في audio_health.json
    removed_from_assets = counts.pop("removed_by_filter", 0)
    report = {
        "policy": "تواشيح وابتهالات وإنشاد بس — مفيش خطب/دروس/مواعظ/قرآن/حديث/مدح/حوارات",
        "checked_at": time.strftime("%Y-%m-%dT%H:%M:%SZ", time.gmtime()),
        "removed_this_run": removed_now,
        "removed_total": max(int(previous_report.get("removed_total") or 0),
                             removed_now + removed_from_assets),
        "removed_reasons_this_run": reasons,
        "sources_seen_last_run": scholars_seen,
        "section_after": {"munshids": len(section), "tracks": total,
                          "from_ibtihalat": counts.get("ibtihalat.json", 0),
                          "from_ebtihalat": counts.get("ebtihalat.json", 0)},
        "section_name_suggestion": "الإنشاد والابتهالات",
        "note": "waaz.json بيفضل بنفس بنيته (scholars → lectures) عشان التطبيق يقراه زي "
                "ما هو؛ اللي اتغير إن العناصر بقت تواشيح وابتهالات بس.",
    }
    write_json(REPORT_PATH, report)

    if HEALTH_PATH.exists():
        try:
            health = read_json(HEALTH_PATH)
            health["religious_content"] = report
            write_json(HEALTH_PATH, health, compact=True)
        except Exception as error:  # noqa: BLE001
            log(f"audio_health.json: {type(error).__name__}")
    return 0


if __name__ == "__main__":
    sys.exit(main())
