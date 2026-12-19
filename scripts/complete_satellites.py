#!/usr/bin/env python3
"""سطور أقمار كل قناة من جدول القناة نفسها بس.

المسموح لكل صف قناة: channels_frequencies.json + channel_sat_map.json
  (معرّف القناة نفسه، أو اسم مطبّع مطابق بالكامل، والـservice_name لازم يطابق).
الممنوع تمامًا على صفوف القنوات: match_channels · match_satellite · sat_frequencies ·
  dropped_transponders — كانت بتوزّع ترددات المباراة على أي قناة تشبه اسمها.

بيكتب: docs/data/channels.json · channels_index.json · channels_ui.json · fixtures.json
        channels_catalog_report.json · satellites_report.json
"""
from __future__ import annotations

import argparse
import collections
import datetime as dt
import json
import os
import pathlib
import re
import unicodedata
import urllib.request

WORKER = os.environ.get("MADRID_WORKER_BASE", "https://madrid-live.mostafahassan1582000.workers.dev")
FILES = {
    "channels_frequencies": "channels_frequencies.json",
    "channel_sat_map": "channel_sat_map.json",
    "match_channels": "match_channels.json",
    "match_satellite": "match_satellite.json",
    "sat_frequencies": "sat_frequencies.json",
    "satellites": "satellites.json",
}
OWN_TABLES = {"channels_frequencies", "channel_sat_map"}
UA = "SaqoulaTV-data/1.0 (+github actions)"
DIACRITICS_RE = re.compile(r"[\u064B-\u0652\u0670]")
HD_RE = re.compile(r"(?<![a-z])(uhd|hd|4k|fhd|raw|en|sd)(?![a-z])")
NON_WORD_RE = re.compile(r"[^0-9a-z\u0600-\u06FF]+")
POS_RE = re.compile(r"(\d{1,3}(?:\.\d+)?)\s*([EW])\b", re.I)
BAD_VALUES = {
    "", "unknown", "undefined", "null", "none", "n/a", "na", "—", "-", "--",
    "لم يعلن", "لم يُعلن", "غير معروف", "غير متاح", "مش معروف",
}
QUALITY_TOKENS = {
    "hd", "fhd", "uhd", "4k", "8k", "sd", "raw", "hevc", "265", "264",
    "fullhd", "full", "1080", "720", "2160", "1080p", "720p", "2160p",
}


def text(value):
    if not isinstance(value, str):
        return None
    cleaned = re.sub(r"\s+", " ", value).strip()
    return cleaned or None


def clean_value(value):
    if not isinstance(value, str):
        return None
    cleaned = text(value)
    if not cleaned or cleaned.lower() in BAD_VALUES:
        return None
    return cleaned


def num(value, digits=1):
    try:
        return round(float(value), digits)
    except (TypeError, ValueError):
        return None


def nicenum(value):
    return round(float(value), 1) if isinstance(value, (int, float)) else None


def fmt_num(value):
    try:
        v = float(value)
    except (TypeError, ValueError):
        return str(value)
    return str(int(v)) if v.is_integer() else str(v)


def parse_position(value):
    if not isinstance(value, str):
        return None
    for m in POS_RE.finditer(value):
        digits = m.group(1)
        if "." not in digits and len(digits) < 2:
            continue
        v = num(digits)
        if v is None:
            continue
        deg = f"{int(v)}.0" if float(v).is_integer() else str(v)
        return f"{deg}{m.group(2).upper()}"
    return None


def norm_position(value):
    p = parse_position(value) or text(value)
    if not p:
        return None
    m = POS_RE.search(p)
    if not m:
        return p
    v = num(m.group(1), 1)
    deg = f"{int(v)}.0" if float(v).is_integer() else str(v)
    return f"{deg}{m.group(2).upper()}"


def nkey(value):
    text_value = unicodedata.normalize("NFKC", str(value or "")).lower()
    text_value = re.sub(r"\u0640+", "", text_value)
    text_value = DIACRITICS_RE.sub("", text_value)
    for old, new in (("أ", "ا"), ("إ", "ا"), ("آ", "ا"), ("ى", "ي"), ("ة", "ه")):
        text_value = text_value.replace(old, new)
    text_value = HD_RE.sub(" ", text_value)
    return NON_WORD_RE.sub("", text_value)


def ckey(value):
    s = "".join(
        c
        for c in unicodedata.normalize("NFKC", str(value or "")).lower()
        if not (0x64B <= ord(c) <= 0x65F or ord(c) in (0x670, 0x640))
    )
    for a, b in (
        ("أ", "ا"), ("إ", "ا"), ("آ", "ا"), ("ٱ", "ا"), ("ى", "ي"), ("ئ", "ي"),
        ("ؤ", "و"), ("ة", "ه"),
    ):
        s = s.replace(a, b)
    s = s.replace("بين سبورت", "بي ان سبورت").replace("بي ان", "bein").replace("بى ان", "bein")
    s = (
        s.replace("beinsports", "bein sports")
        .replace("bein sport ", "bein sports ")
        .replace("سبورتس", "sport")
        .replace("سبورت", "sport")
    )
    out = []
    for token in "".join(c if c.isalnum() else " " for c in s).split():
        if token == "sports":
            token = "sport"
        if token not in QUALITY_TOKENS:
            out.append(token)
    return " ".join(out)


def row_keys(row):
    keys = set()
    for field in ("channel_id", "id", "name_ar", "name_en", "name", "channel_ar", "ledger_name"):
        value = row.get(field)
        if isinstance(value, str) and value.strip():
            key = ckey(value)
            if key:
                keys.add(key)
    for field in ("aliases", "aliases_ar"):
        for alias in row.get(field) or []:
            if isinstance(alias, str):
                key = ckey(alias)
                if key:
                    keys.add(key)
    return keys


def channel_id_of(row):
    for field in ("channel_id", "id"):
        value = row.get(field)
        if isinstance(value, str) and value.strip():
            return text(value)
    return None


def evidence_list(value):
    out = []
    if isinstance(value, list):
        for item in value:
            if isinstance(item, str) and item.strip():
                out.append(item.strip())
            elif isinstance(item, dict):
                label = item.get("url") or item.get("source") or item.get("what")
                if isinstance(label, str) and label.strip():
                    out.append(label.strip())
    elif isinstance(value, str) and value.strip():
        out.append(value.strip())
    return out


SATELLITE_NAMES = {
    "arabsat badr 8": "Badr 8",
    "arabsat badr 7": "Badr 7",
    "arabsat badr 4": "Badr 4",
    "badr 8": "Badr 8",
    "badr 7": "Badr 7",
    "es hail 1": "Es'hail 1",
    "es hail 2": "Es'hail 2",
    "eshail 1": "Es'hail 1",
    "eshail 2": "Es'hail 2",
    "es'hail 1": "Es'hail 1",
    "es'hail 2": "Es'hail 2",
    "hot bird 13f": "Hot Bird 13F",
    "hot bird 13g": "Hot Bird 13G",
    "hotbird 13f": "Hot Bird 13F",
    "hotbird 13g": "Hot Bird 13G",
    "eutelsat 16d": "Eutelsat 16D",
    "eutelsat 16.0e": "Eutelsat 16D",
    "eutelsat 16e": "Eutelsat 16D",
    "eutelsat 7 west a": "Eutelsat 7 West A",
    "eutelsat 7.0w": "Eutelsat 7 West A",
    "eutelsat 7.3w": "Eutelsat 7 West A",
    "eutelsat 8 west b": "Eutelsat 8 West B",
    "eutelsat 8.0w": "Eutelsat 8 West B",
    "eutelsat 36d": "Eutelsat 36D",
    "eutelsat 36.0e": "Eutelsat 36D",
    "eutelsat 9.0e": "Eutelsat 9.0E",
    "türksat 4a": "Türksat 4A",
    "turksat 4a": "Türksat 4A",
    "turksat 42.0e": "Türksat 4A",
    "türksat 42.0e": "Türksat 4A",
    "turksat 5b": "Turksat 5B",
    "hellas sat 39.0e": "Hellas Sat 3",
    "hellas sat 3": "Hellas Sat 3",
    "hellas sat 4": "Hellas Sat 4",
    "al yah 52.5e": "Al Yah 1",
    "al yah 1": "Al Yah 1",
    "dror 1": "Dror 1",
    "intelsat 10-02": "Intelsat 10-02",
    "hispasat 30w": "Hispasat 30W-5",
    "hispasat 30w-5": "Hispasat 30W-5",
    "hispasat 30w-6": "Hispasat 30W-6",
    "astra 1p": "Astra 1P",
    "astra 1n": "Astra 1N",
    "astra 1m": "Astra 1M",
    "astra 3c": "Astra 3C",
    "astra 3b": "Astra 3B",
    "astra 2e": "Astra 2E",
    "astra 2f": "Astra 2F",
    "astra 2g": "Astra 2G",
    "astra 23.5e": "Astra 3C",
    "express amu1": "Express AMU1",
    "nilesat 201": "Nilesat 201",
    "nilesat 301": "Nilesat 301",
    "nilesat 102": "Nilesat 102",
    "nilesat 7.0w": "Nilesat 201",
    "nilesat 7w": "Nilesat 201",
    "al yah": "Al Yah 1",
    "hellas sat": "Hellas Sat 3",
    "hispasat": "Hispasat 30W-5",
    "turksat": "Türksat 4A",
    "badr": "Badr 8",
}


def canonical_satellite(name, position=None):
    raw = text(name)
    pos = norm_position(position) or parse_position(name or "")
    if not raw:
        return None, pos
    base = re.sub(r"\s*\[c-?band\]\s*$", "", raw, flags=re.I).strip()
    base = re.sub(r"^(\d{1,3}(?:\.\d+)?)\s*([EW])\s*(.+)$", r"\3 \1\2", base, flags=re.I).strip()
    base = re.sub(r"\s+(?:\d{1,3}\.\d+|\d{2,3})\s*[EW]\s*$", "", base, flags=re.I).strip()
    low = re.sub(r"\s+", " ", base.lower().replace("’", "'").replace("‘", "'")).strip()
    squid = re.sub(r"\s+", " ", low.replace("-", " ").replace("_", " ")).strip()
    if squid in SATELLITE_NAMES:
        return SATELLITE_NAMES[squid], pos
    if squid.startswith("badrsat"):
        return "Badr 8", pos or "26.0E"
    if squid in ("nilesat", "nile sat"):
        return "Nilesat 201", pos or "7.0W"
    if squid.startswith("nilesat"):
        m = re.search(r"(10[0-9]|20[0-9]|30[0-9])", squid)
        if m:
            return "Nilesat " + m.group(1), pos or "7.0W"
    if squid.startswith("hotbird") or squid.startswith("hot bird"):
        if "13g" in squid:
            return "Hot Bird 13G", pos or "13.0E"
        return "Hot Bird 13F", pos or "13.0E"
    if squid in ("thor 0.8w", "thor"):
        return "Thor 6", pos or "0.8W"
    if squid in ("amos", "azerspace", "bulgariasat", "kazsat 3", "ses", "thaicom", "turkmenälem", "turkmenalem"):
        return (f"{base} {pos}" if pos else base), pos
    if squid.startswith("eutelsat") and re.fullmatch(r"eutelsat\s+\d+(?:\.\d+)?\s*[ew]", squid):
        return (f"Eutelsat {pos}" if pos else "Eutelsat"), pos
    if squid.startswith("astra") and re.fullmatch(r"astra\s+\d+(?:\.\d+)?\s*[ew]", squid):
        return (f"Astra {pos}" if pos else "Astra"), pos
    if squid.startswith("thor") and re.fullmatch(r"thor\s+\d+(?:\.\d+)?\s*[ew]", squid):
        return "Thor 6", pos or "0.8W"
    if squid.startswith("hispasat") and re.fullmatch(r"hispasat\s+[\d\.]+\s*[ew]", squid):
        return "Hispasat 30W-5", pos or "30.0W"
    if not re.search(r"\d", base) and pos:
        return f"{base} {pos}", pos
    return base, pos


def line_key(line):
    return (
        (line.get("satellite") or "").lower(),
        norm_position(line.get("position")) or "",
        nicenum(line.get("frequency")),
        (line.get("polarity") or "").upper() or None,
    )


def make_line(sat, table, row_sources, channel_id):
    if not isinstance(sat, dict) or table not in OWN_TABLES:
        return None
    satellite, position = canonical_satellite(
        sat.get("satellite") or sat.get("sat") or sat.get("name"),
        sat.get("position") or sat.get("sat"),
    )
    frequency = num(sat.get("frequency", sat.get("frequency_mhz")))
    if not frequency or not satellite:
        return None
    encryption = sat.get("encryption")
    if isinstance(encryption, list):
        encryption = next((x for x in encryption if isinstance(x, str) and clean_value(x)), None)
    symbol_rate = sat.get("symbol_rate") or sat.get("symbol_rate_ks") or sat.get("symbol_rate_ksps")
    if isinstance(symbol_rate, str):
        try:
            symbol_rate = int(float(symbol_rate)) if float(symbol_rate).is_integer() else float(symbol_rate)
        except ValueError:
            symbol_rate = None
    status = str(sat.get("status") or "").strip().lower()
    return {
        "satellite": satellite,
        "position": norm_position(sat.get("position")) or position,
        "frequency": frequency,
        "polarity": (clean_value(sat.get("polarity") or sat.get("polarization")) or "").upper() or None,
        "symbol_rate": symbol_rate,
        "fec": clean_value(sat.get("fec")),
        "standard": clean_value(sat.get("standard") or sat.get("system") or sat.get("modulation")),
        "encryption": clean_value(encryption),
        "service_name": clean_value(sat.get("service_name")),
        "transponder_id": clean_value(sat.get("transponder_id") or sat.get("id")),
        "primary": bool(sat.get("primary") or sat.get("primary_line") or sat.get("is_default")),
        "verified": status in {"recorded", "confirmed", "broadcaster_confirmed"} or bool(sat.get("verified")),
        "source": table,
        "sources": sorted(
            set(
                evidence_list(sat.get("sources"))
                + evidence_list(row_sources)
                + [f"{table}:{channel_id or ckey(sat.get('service_name'))}"]
            )
        ),
    }


def merge_lines(lines):
    out = {}
    for line in lines:
        if not isinstance(line, dict):
            continue
        key = line_key(line)
        existing = out.get(key)
        if existing is None:
            out[key] = line
            continue
        for field in ("symbol_rate", "fec", "standard", "encryption", "service_name", "transponder_id", "position"):
            if not existing.get(field) and line.get(field):
                existing[field] = line[field]
        existing["sources"] = sorted(set((existing.get("sources") or []) + (line.get("sources") or [])))
        tags = set((existing.get("source") or "").split("+")) | set((line.get("source") or "").split("+"))
        existing["source"] = "+".join(sorted(t for t in tags if t))
        existing["primary"] = bool(existing.get("primary")) or bool(line.get("primary"))
        existing["verified"] = bool(existing.get("verified")) or bool(line.get("verified"))
    return list(out.values())


def channel_lines(row, cf_rows, csm_rows):
    target_id = channel_id_of(row)
    target_keys = row_keys(row)
    lines = []
    used = set()
    for table, source_rows in (("channels_frequencies", cf_rows), ("channel_sat_map", csm_rows)):
        for source_row in source_rows:
            source_id = channel_id_of(source_row)
            same_id = bool(target_id and source_id and str(target_id).lower() == str(source_id).lower())
            if not same_id and not (row_keys(source_row) & target_keys):
                continue
            row_sources = (
                source_row.get("sources")
                if table == "channels_frequencies"
                else [x.get("url") if isinstance(x, dict) else x for x in (source_row.get("sources") or [])]
            )
            for sat in source_row.get("satellites") or []:
                if not isinstance(sat, dict):
                    continue
                service = clean_value(sat.get("service_name"))
                if service and ckey(service) not in target_keys:
                    continue
                line = make_line(sat, table, row_sources, target_id or source_id)
                if line:
                    lines.append(line)
                    used.add(table)
    lines = merge_lines(lines)
    lines.sort(
        key=lambda l: (
            0 if l.get("primary") else 1,
            (l.get("satellite") or "").lower(),
            float(l.get("frequency") or 0),
        )
    )
    if lines and not any(l.get("primary") for l in lines):
        lines[0]["primary"] = True
    return lines, used


def clean_channel_object(channel):
    removed = []
    for field in (
        "platform", "platform_ar", "commentator", "commentator_ar", "channel",
        "channel_en", "channel_ar", "kind", "name_en", "venue", "venue_ar",
        "referee", "referee_ar",
    ):
        if field in channel and isinstance(channel.get(field), str) and clean_value(channel[field]) is None:
            channel.pop(field, None)
            removed.append(field)
    return removed


def fixture_satellites(row):
    out = []
    for line in (row or {}).get("satellites") or []:
        position = line.get("position") or ""
        parts = [fmt_num(line["frequency"])] if line.get("frequency") is not None else []
        if line.get("polarity"):
            parts.append(str(line["polarity"]))
        if line.get("symbol_rate"):
            symbol = float(line["symbol_rate"])
            parts.append(str(int(symbol)) if symbol.is_integer() else str(line["symbol_rate"]))
        out.append(
            {
                "sat": ((line.get("satellite") or "") + (" " + position if position else "")).strip() or None,
                "tp": " ".join(parts) if parts else None,
                "satellite": line.get("satellite"),
                "position": line.get("position"),
                "frequency": line.get("frequency"),
                "polarity": line.get("polarity"),
                "symbol_rate": line.get("symbol_rate"),
                "fec": line.get("fec"),
                "standard": line.get("standard"),
                "service_name": line.get("service_name"),
                "source": "channels.json:" + (line.get("source") or "own-table"),
                "sources": line.get("sources") or [],
            }
        )
    return out


def fetch_json(name, from_dir):
    if from_dir:
        try:
            return json.loads((pathlib.Path(from_dir) / name).read_text(encoding="utf-8"))
        except Exception as error:  # noqa: BLE001
            print(f"{name}: {error}")
            return None
    try:
        req = urllib.request.Request(f"{WORKER}/v1/file/{name}", headers={"User-Agent": UA})
        with urllib.request.urlopen(req, timeout=90) as resp:
            return json.loads(resp.read().decode("utf-8"))
    except Exception as error:  # noqa: BLE001
        print(f"{name}: {error}")
        return None


def summarize(payload):
    rows = payload.get("channels") or []
    lines = 0
    with_sat = 0
    sats = set()
    for row in rows:
        row_lines = row.get("satellites") or []
        if row_lines:
            with_sat += 1
        lines += len(row_lines)
        for line in row_lines:
            if line.get("satellite"):
                sats.add(canonical_satellite(line.get("satellite"), line.get("position"))[0])
    return {
        "channels": len(rows),
        "with_satellites": with_sat,
        "satellite_lines": lines,
        "distinct_satellites": len([s for s in sats if s]),
        "satellites": sorted([s for s in sats if s]),
    }


def enrich(data_dir: pathlib.Path, loaded: dict, fixtures_path: pathlib.Path | None = None):
    channels_path = data_dir / "channels.json"
    index_path = data_dir / "channels_index.json"
    ui_path = data_dir / "channels_ui.json"
    report_path = data_dir / "channels_catalog_report.json"
    sat_report_path = data_dir / "satellites_report.json"

    payload = json.loads(channels_path.read_text(encoding="utf-8"))
    before = summarize(payload)
    rows = [r for r in payload.get("channels") or [] if isinstance(r, dict)]
    cf_rows = [r for r in (loaded.get("channels_frequencies") or {}).get("channels") or [] if isinstance(r, dict)]
    csm_rows = [r for r in (loaded.get("channel_sat_map") or {}).get("channels") or [] if isinstance(r, dict)]
    sats_meta = loaded.get("satellites") or {}

    lines_by_source = collections.Counter()
    for row in rows:
        lines, used = channel_lines(row, cf_rows, csm_rows)
        row["satellites"] = lines
        row["sources"] = sorted(used)
        row["source"] = " + ".join(row["sources"])
        row["field_sources"] = {
            "name_ar": "channels_frequencies/channel_sat_map",
            "name_en": "channels_frequencies/channel_sat_map",
            "platform": "channels_frequencies/channel_sat_map",
            "kind": "channels_frequencies/channel_sat_map",
            "satellites": " + ".join(
                sorted({tag for line in lines for tag in (line.get("source") or "").split("+") if tag})
            ),
            "satellites.fields": "source+sources على كل سطر قمر — من جدول القناة نفسها بس",
        }
        for line in lines:
            for tag in (line.get("source") or "").split("+"):
                if tag:
                    lines_by_source[tag] += 1

    after = summarize(payload)
    counts = collections.Counter()
    for row in rows:
        counts["channels"] += 1
        if row.get("satellites"):
            counts["with_frequency"] += 1
            counts["frequency_lines"] += len(row["satellites"])
        if row.get("app_only"):
            counts["app_only"] += 1
        if row.get("kind"):
            counts[f"kind_{row['kind']}"] += 1

    satellite_rows = {}
    for row in rows:
        for line in row.get("satellites") or []:
            name = line.get("satellite")
            if not name:
                continue
            bucket = satellite_rows.setdefault(
                (name, norm_position(line.get("position"))),
                {"satellite": name, "position": line.get("position"), "channels": 0},
            )
            bucket["channels"] += 1
    for entry in (sats_meta.get("satellites") if isinstance(sats_meta, dict) else None) or []:
        if not isinstance(entry, dict):
            continue
        name, pos = canonical_satellite(entry.get("name"), entry.get("position"))
        bucket = satellite_rows.setdefault(
            (name, norm_position(pos)), {"satellite": name, "position": pos, "channels": 0}
        )
        if entry.get("name_ar"):
            bucket["name_ar"] = text(entry.get("name_ar"))
        if entry.get("id"):
            bucket["satellite_id"] = text(entry.get("id"))

    generated = dt.datetime.now(dt.timezone.utc).replace(microsecond=0).isoformat().replace("+00:00", "Z")
    payload["generated_at_utc"] = generated
    payload["source"] = "madrid-live worker: channels_frequencies.json + channel_sat_map.json (جدول كل قناة نفسها)"
    payload["counts"] = dict(counts)
    payload["satellites"] = sorted(
        satellite_rows.values(), key=lambda s: (s.get("position") or "", s.get("satellite") or "")
    )
    payload["field_sources"] = {
        "schema": "scripts/complete_satellites.py",
        "channels.name_ar": "channels_frequencies + channel_sat_map",
        "channels.name_en": "channels_frequencies + channel_sat_map",
        "channels.aliases": "channels_frequencies + channel_sat_map",
        "channels.satellites": "channels_frequencies + channel_sat_map — معرّف القناة أو اسم مطبّع كامل، وسطر القمر من صف القناة نفسها",
        "channels.satellites.line": "كل سطر قمر عليه source و sources — مفيش قيمة مخمّنة ومفيش توزيع من مستوى المباراة",
        "satellites": "satellites.json + سطور القنوات",
    }
    payload["note"] = (
        "صف واحد لكل قناة، وسطور الأقمار من جدول القناة نفسها بس (channels_frequencies + channel_sat_map). "
        "match_channels ومستوى المباراة ما بيكتبوش على صفوف القنوات. "
        "الحقل الناقص null مش مخمّن، وأي قيمة زي unknown بتتشال."
    )
    channels_path.write_text(json.dumps(payload, ensure_ascii=False, indent=2) + "\n", encoding="utf-8")

    index_channels = {}
    by_name = {}
    for row in rows:
        index_channels[row["channel_id"]] = {
            "name_ar": row.get("name_ar"),
            "name_en": row.get("name_en"),
            "platform": row.get("platform"),
            "kind": row.get("kind"),
            "satellites": row.get("satellites") or [],
            "source": row.get("source"),
            "field_sources": row.get("field_sources"),
        }
        for name in [row.get("name_ar"), row.get("name_en"), *(row.get("aliases") or [])]:
            key = nkey(name)
            if key:
                by_name.setdefault(key, row["channel_id"])
    index_path.write_text(
        json.dumps(
            {
                "schema": "saqoula-channels-index/1",
                "generated_at_utc": generated,
                "note": "خريطة اسم القناة → سطور أقمارها من جدولها. كل سطر عليه source و sources.",
                "counts": {"channels": len(index_channels), "names": len(by_name)},
                "channels": index_channels,
                "by_name": by_name,
            },
            ensure_ascii=False,
            indent=2,
        )
        + "\n",
        encoding="utf-8",
    )

    ui_rows = []
    for row in rows:
        lines = row.get("satellites") or []
        primary = next((l for l in lines if l.get("primary")), lines[0] if lines else {})
        freq = primary.get("frequency")
        freq_text = None
        if freq is not None:
            freq_text = " ".join(
                x
                for x in [
                    fmt_num(freq),
                    primary.get("polarity") or "",
                    str(primary.get("symbol_rate")) if primary.get("symbol_rate") else "",
                ]
                if x
            )
        ui_rows.append(
            {
                "i": row.get("channel_id"),
                "a": row.get("name_ar") or row.get("name_en") or row.get("channel_id"),
                "e": row.get("name_en"),
                "s": primary.get("satellite"),
                "f": freq_text,
                "st": primary.get("standard"),
                "c": primary.get("encryption"),
                "x": bool(row.get("app_only")),
                "n": len(lines),
            }
        )
    ui_path.write_text(
        json.dumps(
            {
                "schema": "saqoula-channels-ui/1",
                "generated_at_utc": generated,
                "note": "النسخة المختصرة fallback — كل قناة معاها عدد سطور أقمارها في n.",
                "count": len(ui_rows),
                "channels": ui_rows,
            },
            ensure_ascii=False,
            indent=2,
        )
        + "\n",
        encoding="utf-8",
    )

    fixtures_doc = None
    fixtures_path = fixtures_path or (data_dir / "fixtures.json")
    try:
        fixtures_doc = json.loads(fixtures_path.read_text(encoding="utf-8"))
    except Exception:  # noqa: BLE001
        fixtures_doc = None
    catalog_by_id = {str(r.get("channel_id")): r for r in rows if r.get("channel_id")}
    catalog_by_key = {}
    for row in rows:
        for key in row_keys(row):
            catalog_by_key.setdefault(key, row)

    def catalog_row(channel):
        cid = clean_value(channel.get("channel_id"))
        if cid and cid in catalog_by_id:
            return catalog_by_id[cid]
        for name in (channel.get("name"), channel.get("name_ar"), channel.get("name_en")):
            key = ckey(name)
            if key and key in catalog_by_key:
                return catalog_by_key[key]
        return None

    fixture_stats = {"channels": 0, "with_satellites": 0, "unknown_platform": 0, "cleaned_fields": 0}
    if isinstance(fixtures_doc, dict):
        for array_name in ("matches", "results"):
            for entry in fixtures_doc.get(array_name) or []:
                if not isinstance(entry, dict):
                    continue
                fixture_stats["cleaned_fields"] += len(clean_channel_object(entry))
                channels = [c for c in (entry.get("channels") or []) if isinstance(c, dict)]
                for channel in channels:
                    row = catalog_row(channel)
                    channel["satellites"] = fixture_satellites(row)
                    fixture_stats["cleaned_fields"] += len(clean_channel_object(channel))
                    if row is not None:
                        channel["source"] = "channels.json:" + (row.get("source") or "own-table")
                    fixture_stats["channels"] += 1
                    if channel["satellites"]:
                        fixture_stats["with_satellites"] += 1
                        channel["satellites_source"] = "channels.json — صف القناة نفسها"
                flat = []
                seen = set()
                for channel in channels:
                    for sat in channel.get("satellites") or []:
                        key = (
                            (sat.get("satellite") or "").lower(),
                            norm_position(sat.get("position")) or "",
                            nicenum(sat.get("frequency")),
                            (sat.get("polarity") or "").upper() or None,
                        )
                        if key in seen:
                            continue
                        seen.add(key)
                        flat.append(
                            {
                                "sat": sat.get("sat"),
                                "tp": sat.get("tp"),
                                "satellite": sat.get("satellite"),
                                "position": sat.get("position"),
                                "frequency": sat.get("frequency"),
                                "polarity": sat.get("polarity"),
                                "symbol_rate": sat.get("symbol_rate"),
                                "fec": sat.get("fec"),
                                "standard": sat.get("standard"),
                                "service_name": sat.get("service_name"),
                                "source": sat.get("source"),
                                "sources": sat.get("sources") or [],
                            }
                        )
                entry["satellites"] = flat
                entry["satellites_source"] = "channels.json — صف القناة نفسها بس"
                fixture_stats["unknown_platform"] += sum(
                    1 for c in channels if str(c.get("platform") or "").lower() == "unknown"
                )
        fixtures_doc.setdefault("field_sources", {})["channels.satellites"] = (
            "channels.json — صف القناة نفسها (channels_frequencies + channel_sat_map)"
        )
        fixtures_path.write_text(json.dumps(fixtures_doc, ensure_ascii=False, indent=2) + "\n", encoding="utf-8")

    try:
        report = json.loads(report_path.read_text(encoding="utf-8"))
    except Exception:  # noqa: BLE001
        report = {}
    report["generated_at_utc"] = generated
    report["catalog"] = dict(counts)
    report["satellites_covered"] = len([s for s in satellite_rows.values() if s.get("channels")])
    report["fixtures_channels"] = fixture_stats
    report["satellites_completed"] = {
        "before": {k: before[k] for k in ("channels", "with_satellites", "satellite_lines", "distinct_satellites")},
        "after": {k: after[k] for k in ("channels", "with_satellites", "satellite_lines", "distinct_satellites")},
        "sources": ["channels_frequencies", "channel_sat_map"],
        "blocked_sources": ["match_channels", "match_satellite", "sat_frequencies"],
        "note": "سطور القناة من جدولها هي بس — مفيش سطر من مستوى المباراة بيتكتب على صف قناة.",
    }
    report_path.write_text(json.dumps(report, ensure_ascii=False, indent=2) + "\n", encoding="utf-8")

    sat_report = {
        "generated_at_utc": generated,
        "before": before,
        "after": after,
        "added_lines": after["satellite_lines"] - before["satellite_lines"],
        "added_satellites": sorted(set(after["satellites"]) - set(before["satellites"])),
        "removed_satellites": sorted(set(before["satellites"]) - set(after["satellites"])),
        "lines_by_source": dict(lines_by_source),
        "own_tables_only": True,
        "blocked_sources": ["match_channels", "match_satellite", "sat_frequencies"],
        "fixtures_channels": fixture_stats,
        "field_sources": payload["field_sources"],
    }
    sat_report_path.write_text(json.dumps(sat_report, ensure_ascii=False, indent=2) + "\n", encoding="utf-8")
    return sat_report


def main(argv=None):
    parser = argparse.ArgumentParser()
    parser.add_argument("--from-dir", default=None)
    parser.add_argument("--data-dir", default=None)
    parser.add_argument("--fixtures", default=None)
    args = parser.parse_args(argv)
    root = pathlib.Path(__file__).resolve().parent.parent
    data_dir = pathlib.Path(args.data_dir) if args.data_dir else (root / "docs" / "data")
    loaded = {key: fetch_json(name, args.from_dir) for key, name in FILES.items()}
    report = enrich(data_dir, loaded, pathlib.Path(args.fixtures) if args.fixtures else None)
    print(
        json.dumps(
            {k: report[k] for k in ("before", "after", "added_lines", "lines_by_source", "fixtures_channels")},
            ensure_ascii=False,
        )
    )
    return 0


if __name__ == "__main__":
    raise SystemExit(main())
