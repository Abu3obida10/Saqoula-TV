#!/usr/bin/env python3
# -*- coding: utf-8 -*-
"""يبني داتا المصحف (نص عثماني كامل + 114 سورة) وحصن المسلم الكامل من مصادره."""
import json, os, re, sys, urllib.request, concurrent.futures

ROOT = os.path.dirname(os.path.dirname(os.path.abspath(__file__)))
ASSETS = os.path.join(ROOT, "app", "src", "main", "assets")
UA = {"User-Agent": "SaqoulaTV-build/1.0 (+https://github.com/Abu3obida10/Saqoula-TV)"}

def fetch(url, timeout=90, binary=False):
    req = urllib.request.Request(url, headers=UA)
    with urllib.request.urlopen(req, timeout=timeout) as r:
        data = r.read()
    return data if binary else data.decode("utf-8-sig", errors="replace")

def fetch_json(urls, timeout=90):
    last = None
    for u in (urls if isinstance(urls, list) else [urls]):
        try:
            return json.loads(fetch(u, timeout=timeout))
        except Exception as e:
            last = e
            print("WARN fetch failed:", u, e, file=sys.stderr)
    raise last


def build_quran():
    data = None
    try:
        data = fetch_json("https://api.quran.com/api/v4/quran/verses/uthmani")
        verses = data["verses"]
        parsed = []
        for v in verses:
            s, a = v["verse_key"].split(":")
            parsed.append((int(s), int(a), v["text_uthmani"].strip()))
    except Exception as e:
        print("quran.com failed, trying alquran.cloud:", e, file=sys.stderr)
        data = fetch_json("https://api.alquran.cloud/v1/quran/quran-uthmani")
        parsed = []
        for s in data["data"]["surahs"]:
            for a in s["ayahs"]:
                parsed.append((s["number"], a["numberInSurah"], a["text"].strip()))
    assert len(parsed) == 6236, f"expected 6236 ayahs, got {len(parsed)}"

    chapters = None
    try:
        ch = fetch_json("https://api.quran.com/api/v4/chapters?language=ar")
        chapters = {c["id"]: c for c in ch["chapters"]}
    except Exception as e:
        print("chapters fetch failed:", e, file=sys.stderr)
        chapters = {}

    # fallback names من ملف suwar القديم لو الـAPI فشل
    old_names = {}
    old_path = os.path.join(ASSETS, "suwar.json")
    if os.path.exists(old_path):
        try:
            oj = json.load(open(old_path, encoding="utf-8"))
            if isinstance(oj.get("names"), list):
                for i, n in enumerate(oj["names"]):
                    old_names[i + 1] = n
        except Exception:
            pass

    by_surah = {}
    for s, a, t in sorted(parsed):
        by_surah.setdefault(s, []).append(t)

    surahs = []
    names = []
    for sid in range(1, 115):
        ayahs = by_surah.get(sid, [])
        c = chapters.get(sid)
        name = (c or {}).get("name_arabic") or old_names.get(sid) or f"سورة {sid}"
        if not c and old_names.get(sid):
            name = old_names[sid]
        name = name.replace("ابراهيم", "إبراهيم").replace("سبإ", "سبأ").replace("الانسان", "الإنسان").replace("الإنشقاق", "الانشقاق")
        place = "مكية" if ((c or {}).get("revelation_place") == "makkah") else ("مدنية" if c else ("مكية" if sid in (1,) else "مكية"))
        surahs.append({"id": sid, "name": name, "place": place, "ayahs": ayahs})
        names.append(name)

    assert len(surahs) == 114 and sum(len(s["ayahs"]) for s in surahs) == 6236
    out = {"source": "api.quran.com/api/v4/quran/verses/uthmani", "ayahCount": 6236, "surahs": surahs}
    with open(os.path.join(ASSETS, "verses.json"), "w", encoding="utf-8") as f:
        json.dump(out, f, ensure_ascii=False, separators=(",", ":"))
    suwar = {"names": names, "surahs": [{"id": s["id"], "name": s["name"], "place": s["place"], "ayahs": len(s["ayahs"])} for s in surahs]}
    with open(os.path.join(ASSETS, "suwar.json"), "w", encoding="utf-8") as f:
        json.dump(suwar, f, ensure_ascii=False, separators=(",", ":"))
    print(f"quran: 114 surahs, 6236 ayahs, verses.json={os.path.getsize(os.path.join(ASSETS,'verses.json'))} bytes")
    return surahs


AR_DIAC = re.compile(r"[\u0610-\u061A\u064B-\u065F\u0670\u06D6-\u06ED\u0640]")
AR_NORM = str.maketrans({"أ": "ا", "إ": "ا", "آ": "ا", "ٱ": "ا", "ى": "ي", "ئ": "ي", "ؤ": "و", "ة": "ه", "ء": ""})

def norm_ar(s):
    s = AR_DIAC.sub("", s or "")
    s = s.translate(AR_NORM)
    s = re.sub(r"[^\w\u0600-\u06FF]+", "", s)
    return s


def load_takhrij_sources():
    """قايمة (نص مطبّع، تخريج) من مصدرين موثوقين."""
    entries = []
    try:
        j = fetch_json("https://raw.githubusercontent.com/sehalhussain/Hadith-Dua-assets/main/duas-adhkar-hisnul-muslim.json")
        for seg in j.get("segments", []):
            for cat in seg.get("categories", []):
                for t in cat.get("titles", []):
                    for d in t.get("duas", []):
                        a = d.get("arabic") or ""
                        src = (d.get("source") or "").strip()
                        if a and src:
                            entries.append((norm_ar(a), src))
    except Exception as e:
        print("WARN takhrij repo1 failed:", e, file=sys.stderr)
    try:
        for offset in (0, 100, 200):
            u = f"https://datasets-server.huggingface.co/rows?dataset=M-AI-C%2Fhisnulmuslim&config=default&split=train&offset={offset}&length=100"
            j = fetch_json(u)
            for row in j.get("rows", []):
                r = row.get("row", {})
                a = r.get("arabic") or ""
                en = r.get("english") or ""
                src = ""
                if "Reference:" in en:
                    src = en.split("Reference:", 1)[1].strip()
                    src = re.sub(r"\s+", " ", src)
                    src = re.sub(r"^Hisn al-Muslim\s*\d+\s*", "", src).strip()
                    if len(src) > 220:
                        src = src[:217].rsplit(" ", 1)[0] + "…"
                if a and src:
                    entries.append((norm_ar(a), src))
            if j.get("rows") is None or len(j.get("rows", [])) < 100:
                break
    except Exception as e:
        print("WARN takhrij HF failed:", e, file=sys.stderr)
    print(f"takhrij sources: {len(entries)}")
    return entries


def find_takhrij(text_norm, sources):
    if not text_norm:
        return ""
    for n, src in sources:
        if n and (n == text_norm or (len(n) > 40 and text_norm.startswith(n[:50])) or (len(text_norm) > 40 and n.startswith(text_norm[:50]))):
            return src
    head = text_norm[:60]
    best = None
    for n, src in sources:
        if n and head and (head in n or n[:60] in text_norm):
            if best is None or len(n) > len(best[0]):
                best = (n, src)
    return best[1] if best else ""


def build_hisn():
    husn = fetch_json("https://www.hisnmuslim.com/api/ar/husn_ar.json")
    entries = husn.get("العربية") or husn.get("arabic") or []
    assert isinstance(entries, list) and len(entries) >= 120, f"unexpected husn entries {len(entries)}"
    sources = load_takhrij_sources()

    def one(e):
        cid = int(e["ID"])
        title = (e.get("TITLE") or "").strip()
        url = (e.get("TEXT") or "").strip()
        if not url:
            url = f"https://www.hisnmuslim.com/api/ar/{cid}.json"
        if url.startswith("//"):
            url = "https:" + url
        elif url.startswith("/"):
            url = "https://www.hisnmuslim.com" + url
        elif not url.startswith("http"):
            url = "https://" + url
        obj = fetch_json(url)
        items = []
        for key, val in obj.items():
            if not isinstance(val, list):
                continue
            for it in val:
                if not isinstance(it, dict):
                    continue
                text = (it.get("ARABIC_TEXT") or "").strip()
                if not text:
                    continue
                rep = 1
                try:
                    rep = max(1, int(it.get("REPEAT") or 1))
                except Exception:
                    rep = 1
                audio = (it.get("AUDIO") or "").strip()
                if audio.startswith("//"):
                    audio = "https:" + audio
                elif audio.startswith("www."):
                    audio = "https://" + audio
                elif audio.startswith("/"):
                    audio = "https://www.hisnmuslim.com" + audio
                ref = find_takhrij(norm_ar(text), sources)
                item = {"text": text, "repeat": rep, "reference": "", "audioUrl": audio if audio.startswith("http") else ""}
                if ref:
                    item["reference"] = ref
                items.append(item)
        return {"id": cid, "title": title or f"باب {cid}", "items": items}

    chapters = []
    with concurrent.futures.ThreadPoolExecutor(max_workers=8) as ex:
        futs = {ex.submit(one, e): e for e in entries}
        for fut in concurrent.futures.as_completed(futs):
            e = futs[fut]
            try:
                ch = fut.result()
                if ch["items"]:
                    chapters.append(ch)
            except Exception as err:
                print("WARN chapter failed:", e.get("ID"), e.get("TITLE"), err, file=sys.stderr)
    chapters.sort(key=lambda c: c["id"])
    chapters = [c for c in chapters if c["items"]]
    total_items = sum(len(c["items"]) for c in chapters)
    with_ref = sum(1 for c in chapters for i in c["items"] if i["reference"])
    assert len(chapters) >= 120 and total_items >= 200, f"hisn too small: {len(chapters)} chapters, {total_items} items"
    out = {"source": "hisnmuslim.com", "count": len(chapters), "itemCount": total_items, "chapters": chapters}
    with open(os.path.join(ASSETS, "athkar.json"), "w", encoding="utf-8") as f:
        json.dump(out, f, ensure_ascii=False, separators=(",", ":"))
    print(f"hisn: {len(chapters)} chapters, {total_items} adhkar, {with_ref} with takhrij, athkar.json={os.path.getsize(os.path.join(ASSETS,'athkar.json'))} bytes")


if __name__ == "__main__":
    build_quran()
    build_hisn()
