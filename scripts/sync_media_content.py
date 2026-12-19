#!/usr/bin/env python3
# -*- coding: utf-8 -*-
"""0.92.2 — مزامنة فهرس «أفلام ومسلسلات» من Mood TV Firestore (مشروع vividplayer-92cdc).

بيقرا المجموعات المفتوحة على Firestore REST من غير أي مفتاح أو توكن (قواعد القراءة عامة):
  categories · series · episodes
وبيكتب:
  docs/data/media_content.json  — فهرس مضغوط (تصنيفات + أعمال + حلقات بكل السيرفرات)
  docs/data/media_report.json   — أرقام التحديث (عدد كل نوع، الهوستات، حجم الملف)

الملفات دي بيتغذا منها تطبيق Espi TV: شاشة «أفلام ومسلسلات» بتجيب الفهرس من GitHub
على فتح الشاشة وبتخزنه في الكاش. مفيش أي أسرار في السكربت ولا في الريبو.
"""
import hashlib
import json
import os
import sys
import time
import urllib.parse
import urllib.request
from collections import Counter
from datetime import datetime, timezone

BASE = "https://firestore.googleapis.com/v1/projects/vividplayer-92cdc/databases/(default)/documents"
COLLECTIONS = ("categories", "series", "episodes")
PAGE_SIZE = 300
MAX_PAGES = 800
UA = "SaqoulaTV-media-sync/1.0 (+https://github.com/Abu3obida10/Saqoula-TV)"


def http_json(url, attempts=4):
    last = None
    for attempt in range(1, attempts + 1):
        try:
            req = urllib.request.Request(url, headers={"User-Agent": UA, "Accept": "application/json"})
            with urllib.request.urlopen(req, timeout=45) as resp:
                return json.loads(resp.read().decode("utf-8"))
        except Exception as error:  # noqa: BLE001
            last = error
            if attempt < attempts:
                time.sleep(2.0 * attempt)
    raise RuntimeError("fetch failed: %s — %s" % (url, last))


def fetch_collection(name):
    docs = []
    token = None
    for page in range(1, MAX_PAGES + 1):
        params = {"pageSize": str(PAGE_SIZE)}
        if token:
            params["pageToken"] = token
        url = "%s/%s?%s" % (BASE, name, urllib.parse.urlencode(params))
        data = http_json(url)
        batch = data.get("documents") or []
        docs.extend(batch)
        token = data.get("nextPageToken")
        if not token or not batch:
            break
        if page % 10 == 0:
            print("  %s: %d docs…" % (name, len(docs)), flush=True)
    print("%s: %d docs" % (name, len(docs)), flush=True)
    return docs


def decode_value(value):
    if not isinstance(value, dict):
        return None
    if "stringValue" in value:
        return value["stringValue"]
    if "integerValue" in value:
        try:
            return int(value["integerValue"])
        except (TypeError, ValueError):
            return None
    if "doubleValue" in value:
        try:
            return float(value["doubleValue"])
        except (TypeError, ValueError):
            return None
    if "booleanValue" in value:
        return bool(value["booleanValue"])
    if "nullValue" in value:
        return None
    if "timestampValue" in value:
        return value["timestampValue"]
    if "arrayValue" in value:
        return [decode_value(v) for v in (value["arrayValue"].get("values") or [])]
    if "mapValue" in value:
        return decode_fields(value["mapValue"].get("fields") or {})
    if "referenceValue" in value:
        return value["referenceValue"]
    if "geoPointValue" in value:
        return value["geoPointValue"]
    return None


def decode_fields(fields):
    return {key: decode_value(value) for key, value in (fields or {}).items()}


def doc_id(doc):
    return doc.get("name", "").rsplit("/", 1)[-1]


def text(value):
    if value is None:
        return ""
    if isinstance(value, str):
        return value.strip()
    if isinstance(value, (int, float)):
        return str(value)
    return ""


def num(value):
    try:
        return float(value)
    except (TypeError, ValueError):
        return 0.0


def main():
    root = os.getcwd()
    docs = {}
    for name in COLLECTIONS:
        try:
            docs[name] = fetch_collection(name)
        except Exception as error:  # noqa: BLE001
            print("ERROR %s: %s" % (name, error), file=sys.stderr, flush=True)
            docs[name] = None

    if not docs.get("categories"):
        print("no categories returned — abort", file=sys.stderr)
        sys.exit(1)

    categories = []
    cat_type = {}
    for doc in docs["categories"]:
        f = decode_fields(doc.get("fields"))
        cid = doc_id(doc)
        ctype = text(f.get("type")) or "other"
        cat_type[cid] = ctype
        categories.append({
            "id": cid,
            "name": text(f.get("name")) or cid,
            "type": ctype,
            "image": text(f.get("imageUrl")),
            "order": int(num(f.get("order"))),
        })
    categories.sort(key=lambda c: (c["order"], c["name"].lower()))

    series_docs = docs.get("series") or []
    episode_docs = docs.get("episodes") or []

    items = []
    item_by_id = {}
    for doc in series_docs:
        f = decode_fields(doc.get("fields"))
        sid = doc_id(doc)
        cid = text(f.get("categoryId"))
        ctype = cat_type.get(cid, "")
        kind = "movie" if ctype == "movies" else ("anime" if ctype == "animation" else "series")
        streams = []
        for q, key in (("1080p", "stream1080p"), ("720p", "stream720p"),
                       ("480p", "stream480p"), ("360p", "stream360p"), ("auto", "url")):
            u = text(f.get(key))
            if (u.startswith("http://") or u.startswith("https://")) and not any(x[1] == u for x in streams):
                streams.append([q, u])
        if kind == "series" and streams and not text(f.get("episodeCount")):
            kind = "movie"
        item = {
            "id": sid,
            "kind": kind,
            "name": text(f.get("name")) or sid,
            "year": text(f.get("year")),
            "poster": text(f.get("posterUrl")),
            "backdrop": text(f.get("backdropUrl")),
            "overview": text(f.get("overview")) or text(f.get("description_ar")),
            "genre": text(f.get("tmdbGenres")) or text(f.get("genre")),
            "rating": round(num(f.get("tmdbRating") or f.get("rating")), 2),
            "category": cid,
            "language": text(f.get("language")),
            "seasons": int(num(f.get("tmdbSeasons"))),
            "episodeCount": int(num(f.get("episodeCount"))),
            "order": int(num(f.get("order"))),
            "source": text(f.get("source")) or "mood",
        }
        if streams:
            item["streams"] = streams
        cast = text(f.get("cast"))
        if cast:
            item["cast"] = cast
        director = text(f.get("director"))
        if director:
            item["director"] = director
        items.append(item)
        item_by_id[sid] = item

    items.sort(key=lambda it: (it.get("order", 0), it["name"].lower()))

    episodes = []
    skipped_no_url = 0
    skipped_orphan = 0
    host_counter = Counter()
    for doc in episode_docs:
        f = decode_fields(doc.get("fields"))
        sid = text(f.get("seriesId"))
        url_list = []
        qual = f.get("qualities")
        if isinstance(qual, list):
            for entry in qual:
                if not isinstance(entry, dict):
                    continue
                u = text(entry.get("url"))
                q = text(entry.get("quality"))
                if (u.startswith("http://") or u.startswith("https://")) and [q, u] not in url_list:
                    url_list.append([q or "auto", u])
        for q, key in (("1080p", "stream1080p"), ("720p", "stream720p"),
                       ("480p", "stream480p"), ("360p", "stream360p"), ("auto", "url")):
            u = text(f.get(key))
            if u.startswith("http://") or u.startswith("https://"):
                if not any(existing[1] == u for existing in url_list):
                    url_list.append([q, u])
        if not url_list:
            skipped_no_url += 1
            continue
        if sid and sid not in item_by_id:
            skipped_orphan += 1
        for _, u in url_list:
            host = urllib.parse.urlparse(u).netloc.lower()
            if host:
                host_counter[host] += 1
        episodes.append([
            sid,
            text(f.get("name")) or doc_id(doc),
            int(num(f.get("season"))),
            int(num(f.get("episode"))),
            text(f.get("imageUrl")),
            url_list,
        ])
    episodes.sort(key=lambda e: (e[0], e[2], e[3], e[1].lower()))

    counts_by_kind = Counter(it["kind"] for it in items)
    counts_by_cat = Counter(it["category"] for it in items)
    episodes_by_series = Counter(e[0] for e in episodes)
    for it in items:
        it["episodes"] = episodes_by_series.get(it["id"], 0)

    now = datetime.now(timezone.utc).strftime("%Y-%m-%dT%H:%M:%SZ")
    signature_src = json.dumps({
        "categories": categories,
        "items": items,
        "episodes": episodes,
    }, ensure_ascii=False, sort_keys=True, separators=(",", ":"))
    signature = hashlib.sha256(signature_src.encode("utf-8")).hexdigest()[:16]
    out_path = os.path.join(root, "docs", "data", "media_content.json")
    if os.path.isfile(out_path):
        try:
            with open(out_path, encoding="utf-8") as fh:
                existing = json.load(fh)
            if existing.get("sig") == signature:
                print("media_content unchanged (sig=%s) — skip write" % signature)
                return
        except Exception:  # noqa: BLE001
            pass
    payload = {
        "v": 1,
        "sig": signature,
        "updated": now,
        "source": "Mood TV Firestore · vividplayer-92cdc",
        "counts": {
            "categories": len(categories),
            "items": len(items),
            "movies": counts_by_kind.get("movie", 0),
            "series": counts_by_kind.get("series", 0),
            "anime": counts_by_kind.get("anime", 0),
            "episodes": len(episodes),
        },
        "categories": categories,
        "items": items,
        "episodes": episodes,
    }

    os.makedirs(os.path.join(root, "docs", "data"), exist_ok=True)
    with open(out_path, "w", encoding="utf-8") as fh:
        json.dump(payload, fh, ensure_ascii=False, separators=(",", ":"))

    size_bytes = os.path.getsize(out_path)
    report = {
        "updated": now,
        "sig": signature,
        "source": "Mood TV (com.tvmd.app) Firestore vividplayer-92cdc — قراءة عامة بدون مفاتيح",
        "collections": {k: (len(v) if v is not None else None) for k, v in docs.items()},
        "counts": payload["counts"],
        "categories_by_type": dict(Counter(c["type"] for c in categories)),
        "items_by_kind": dict(counts_by_kind),
        "episodes_skipped_no_url": skipped_no_url,
        "episodes_orphans": skipped_orphan,
        "stream_hosts": dict(host_counter.most_common(15)),
        "top_categories": [
            {
                "id": cid,
                "name": next((c["name"] for c in categories if c["id"] == cid), cid),
                "type": cat_type.get(cid, ""),
                "items": count,
            }
            for cid, count in counts_by_cat.most_common(25)
        ],
        "file_bytes": size_bytes,
    }
    rep_path = os.path.join(root, "docs", "data", "media_report.json")
    with open(rep_path, "w", encoding="utf-8") as fh:
        json.dump(report, fh, ensure_ascii=False, indent=1)
    print(json.dumps(report, ensure_ascii=False, indent=1))


if __name__ == "__main__":
    main()
