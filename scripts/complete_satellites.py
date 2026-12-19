#!/usr/bin/env python3
"""استكمال كل الأقمار والترددات لكل قناة من كل المصادر.

بيرجع يقرا:
  docs/data/channels.json        (اللي بناه build_channels_catalog.py)
  docs/data/fixtures.json
  ملفات الوركر: channels_frequencies.json · channel_sat_map.json ·
  match_channels.json · match_satellite.json · sat_frequencies.json · satellites.json

وبيكتب:
  docs/data/channels.json        كل سطور الأقمار لكل قناة — من غير حذف ولا تكرار،
                                 وكل سطر عليه source + sources
  docs/data/channels_index.json
  docs/data/channels_ui.json
  docs/data/fixtures.json        قنوات المباراة عليها كل أقمارها من الكتالوج + match_channels
  docs/data/channels_catalog_report.json (بيتحدّث)
  docs/data/satellites_report.json (قبل/بعد)

قواعد:
  - ممنوع نخترع قيمة: كل قمر/تردد من مصدره بالنص.
  - ممنوع نحذف سطر قمر موجود في channels.json قبل كده.
  - التكرار بيتشال بمفتاح (قمر + موضع + تردد + قطبية) بعد توحيد أسماء الأقمار.
"""

from __future__ import annotations

import argparse
import collections
import copy
import datetime as dt
import difflib
import json
import os
import pathlib
import re
import sys
import unicodedata
import urllib.request

WORKER = os.environ.get(
    "MADRID_WORKER_BASE", "https://madrid-live.mostafahassan1582000.workers.dev"
)
FILES = {
    "channels_frequencies": "channels_frequencies.json",
    "channel_sat_map": "channel_sat_map.json",
    "match_channels": "match_channels.json",
    "match_satellite": "match_satellite.json",
    "sat_frequencies": "sat_frequencies.json",
    "satellites": "satellites.json",
}
UA = "SaqoulaTV-data/1.0 (+github actions)"
DIACRITICS_RE = re.compile(r"[\u064B-\u0652\u0670]")
HD_RE = re.compile(r"(?<![a-z])(uhd|hd|4k|fhd|raw|en|sd)(?![a-z])")
NON_WORD_RE = re.compile(r"[^0-9a-z\u0600-\u06FF]+")
POS_RE = re.compile(r"(\d{1,3}(?:\.\d+)?)\s*([EW])\b", re.I)


def text(value):
    if not isinstance(value, str):
        return None
    cleaned = re.sub(r"\s+", " ", value).strip()
    return cleaned or None


def num(value, digits=1):
    try:
        return round(float(value), digits)
    except (TypeError, ValueError):
        return None


def parse_position(value):
    if not isinstance(value, str):
        return None
    for m in POS_RE.finditer(value):
        digits = m.group(1)
        # «2E» في «Astra 2E» اسم موديل مش درجة — الدرجة لازم فاصلة عشرية أو رقمين («26E»).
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


def canonical_satellite(name, position=None):
    """توحيد أسماء الأقمار اللي ليها نفس الاسم في أكتر من مصدر."""
    raw = text(name)
    pos = norm_position(position) or parse_position(name or "")
    if not raw:
        return None, pos
    base = re.sub(r"\s*\[c-?band\]\s*$", "", raw, flags=re.I).strip()
    base = re.sub(r"^(\d{1,3}(?:\.\d+)?)\s*([EW])\s*(.+)$", r"\3 \1\2", base, flags=re.I).strip()
    base = re.sub(r"\s+(?:\d{1,3}\.\d+|\d{2,3})\s*[EW]\s*$", "", base, flags=re.I).strip()
    low = base.lower().replace("’", "'").replace("‘", "'")
    low = re.sub(r"\s+", " ", low).strip()
    squid = low.replace("-", " ").replace("_", " ")
    squid = re.sub(r"\s+", " ", squid).strip()
    table = {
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
    if squid in table:
        return table[squid], pos
    if squid.startswith("badrsat"):
        return "Badr 8", pos or "26.0E"
    if squid in ("nilesat", "nile sat"):
        return "Nilesat 201", pos or "7.0W"
    if squid.startswith("nilesat"):
        m = re.search(r"(10[0-9]|20[0-9]|30[0-9])", squid)
        if m:
            return "Nilesat " + m.group(1), pos or "7.0W"
    if squid.startswith("hotbird") or squid.startswith("hot bird"):
        if "13f" in squid:
            return "Hot Bird 13F", pos or "13.0E"
        if "13g" in squid:
            return "Hot Bird 13G", pos or "13.0E"
        return "Hot Bird 13F", pos or "13.0E"
    if squid in ("thor 0.8w", "thor"):
        return "Thor 6", pos or "0.8W"
    if squid in ("amos", "azerspace", "bulgariasat", "kazsat 3", "ses", "thaicom", "turkmenälem", "turkmenalem"):
        if pos:
            return f"{base} {pos}", pos
        return base, pos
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
    sat = (line.get("satellite") or "").lower()
    pos = norm_position(line.get("position")) or ""
    freq = line.get("frequency")
    freq_key = round(float(freq), 1) if isinstance(freq, (int, float)) else None
    pol = (line.get("polarity") or "").upper()
    return (sat, pos, freq_key, pol)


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


class Catalog:
    def __init__(self, payload):
        self.payload = payload
        self.rows = [r for r in payload.get("channels") or [] if isinstance(r, dict)]
        self.by_id = {}
        self.by_key = {}
        self.refresh_index()

    def refresh_index(self):
        self.by_id = {}
        self.by_key = {}
        for row in self.rows:
            cid = text(row.get("channel_id"))
            if cid:
                self.by_id[cid] = row
            names = [row.get("name_ar"), row.get("name_en")]
            names += [a for a in (row.get("aliases") or []) if isinstance(a, str)]
            for name in names:
                key = nkey(name)
                if key:
                    self.by_key.setdefault(key, row)

    def find(self, channel_id=None, names=()):
        if channel_id and channel_id in self.by_id:
            return self.by_id[channel_id]
        for name in names:
            if not name:
                continue
            k = nkey(name)
            if k and k in self.by_key:
                return self.by_key[k]
        # fuzzy fallback for names with extra words like "beIN Sports 1 HD"
        for name in names:
            if not name:
                continue
            k = nkey(name)
            if not k or len(k) < 4:
                continue
            matches = difflib.get_close_matches(k, list(self.by_key), n=3, cutoff=0.92)
            candidates = {id(self.by_key[m]) for m in matches}
            if len(candidates) == 1:
                return self.by_key[matches[0]]
        return None

    def add_line(self, row, sat, source, extra_sources=None, extra=None):
        if not isinstance(sat, dict):
            return False
        satellite, position = canonical_satellite(
            sat.get("satellite") or sat.get("sat") or sat.get("name"),
            sat.get("position") or sat.get("sat"),
        )
        freq = num(sat.get("frequency", sat.get("frequency_mhz")))
        polarity = (text(sat.get("polarity") or sat.get("polarization")) or "").upper() or None
        if not satellite and not position:
            return False
        entry = {
            "satellite": satellite,
            "position": position or parse_position(sat.get("sat") or sat.get("satellite")),
            "frequency": freq,
            "polarity": polarity,
            "symbol_rate": sat.get("symbol_rate")
            or sat.get("symbol_rate_ks")
            or sat.get("symbol_rate_ksps"),
            "fec": text(sat.get("fec")),
            "standard": text(sat.get("standard") or sat.get("system") or sat.get("modulation")),
            "encryption": text(sat.get("encryption"))
            if not isinstance(sat.get("encryption"), list)
            else (text((sat.get("encryption") or [None])[0])),
            "service_name": text(sat.get("service_name")),
            "transponder_id": text(sat.get("transponder_id") or sat.get("id")),
            "primary": bool(
                sat.get("primary")
                or sat.get("primary_line")
                or sat.get("is_default")
                or sat.get("primary_line") is True
            ),
            "verified": bool(sat.get("verified", sat.get("verified_in_round", False))),
            "source": source,
            "sources": sorted(
                set(evidence_list(extra_sources) + evidence_list(sat.get("sources")))
            ),
        }
        if extra:
            for k, v in extra.items():
                if v is not None and not entry.get(k):
                    entry[k] = v
        existing = None
        key = line_key(entry)
        for line in row.setdefault("satellites", []):
            if line_key(line) == key:
                existing = line
                break
        if existing is None:
            # لو نفس القمر ونفس التردد بس بدون قطبية، اعتبره نفس السطر
            for line in row["satellites"]:
                if (
                    (line.get("satellite") or "").lower() == (entry["satellite"] or "").lower()
                    and nicenum(line.get("frequency")) == nicenum(entry.get("frequency"))
                    and nicenum(entry.get("frequency")) is not None
                    and not line.get("polarity")
                    and not entry.get("polarity")
                ):
                    existing = line
                    break
        if existing is None:
            row["satellites"].append(entry)
            return True
        # دمج: منمسحش حاجة، بنكمّل الناقص ونجمع المصادر
        for field in (
            "symbol_rate", "fec", "standard", "encryption", "service_name",
            "transponder_id", "satellite", "position", "polarity",
        ):
            if not existing.get(field) and entry.get(field):
                existing[field] = entry[field]
        existing["verified"] = bool(existing.get("verified")) or entry["verified"]
        existing["primary"] = bool(existing.get("primary")) or entry["primary"]
        srcs = set()
        for item in (existing.get("sources") or []) + entry.get("sources") or []:
            if isinstance(item, str) and item:
                srcs.add(item)
        existing["sources"] = sorted(srcs)
        old_source = existing.get("source")
        if not old_source:
            existing["source"] = entry["source"]
        elif entry["source"] and entry["source"] not in old_source.split("+"):
            existing["source"] = old_source + "+" + entry["source"]
        return False


def nicenum(value):
    return round(float(value), 1) if isinstance(value, (int, float)) else None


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
    cat = Catalog(payload)
    cf = loaded.get("channels_frequencies") or {}
    csm = loaded.get("channel_sat_map") or {}
    mc = loaded.get("match_channels") or {}
    ms = loaded.get("match_satellite") or {}
    tps = loaded.get("sat_frequencies") or {}
    sats_meta = loaded.get("satellites") or {}

    # توحيد أسماء كل السطور الموجودة أصلاً + دمج المكرر بنفس المفتاح
    for row in cat.rows:
        normalized = []
        for line in row.get("satellites") or []:
            if not isinstance(line, dict):
                continue
            name, pos = canonical_satellite(line.get("satellite"), line.get("position"))
            line["satellite"] = name or line.get("satellite")
            line["position"] = norm_position(line.get("position")) or pos or line.get("position")
            if not line.get("source"):
                line["source"] = "channels.json"
            if not isinstance(line.get("sources"), list):
                line["sources"] = evidence_list(line.get("sources"))
            normalized.append(line)
        merged = []
        for line in normalized:
            found = None
            key = line_key(line)
            for prev in merged:
                if line_key(prev) == key:
                    found = prev
                    break
            if found is None:
                merged.append(line)
            else:
                for field in (
                    "symbol_rate", "fec", "standard", "encryption", "service_name",
                    "transponder_id", "satellite", "position", "polarity",
                ):
                    if not found.get(field) and line.get(field):
                        found[field] = line.get(field)
                found["verified"] = bool(found.get("verified")) or bool(line.get("verified"))
                found["primary"] = bool(found.get("primary")) or bool(line.get("primary"))
                srcs = set(
                    [x for x in (found.get("sources") or []) if isinstance(x, str)]
                    + [x for x in (line.get("sources") or []) if isinstance(x, str)]
                )
                found["sources"] = sorted(srcs)
        row["satellites"] = merged

    # 1) channels_frequencies: satellites + frequency_dropped
    for channel in cf.get("channels") or []:
        if not isinstance(channel, dict):
            continue
        row = cat.find(text(channel.get("channel_id")))
        if row is None:
            continue
        for sat in channel.get("satellites") or []:
            if isinstance(sat, dict):
                cat.add_line(row, sat, "channels_frequencies", sat.get("sources"))
        for sat in channel.get("frequency_dropped") or []:
            if isinstance(sat, dict):
                cat.add_line(row, sat, "channels_frequencies:frequency_dropped", sat.get("sources"))

    # 2) channel_sat_map: satellites + dropped_transponders (ترددات إضافية على نفس القمر)
    pos_to_names = collections.defaultdict(collections.Counter)
    for row in cat.rows:
        for line in row.get("satellites") or []:
            if line.get("position") and line.get("satellite"):
                pos_to_names[norm_position(line.get("position"))][line["satellite"]] += 1
    for channel in csm.get("channels") or []:
        if not isinstance(channel, dict):
            continue
        row = cat.find(text(channel.get("id")), (channel.get("name"), channel.get("name_ar")))
        if row is None:
            continue
        sources = channel.get("sources")
        for sat in channel.get("satellites") or []:
            if isinstance(sat, dict):
                cat.add_line(row, sat, "channel_sat_map", sources)
        for sat in channel.get("dropped_transponders") or []:
            if not isinstance(sat, dict):
                continue
            pos = norm_position(sat.get("position"))
            name = None
            # من سطور نفس القناة على نفس الموضع
            for line in row.get("satellites") or []:
                if norm_position(line.get("position")) == pos and line.get("satellite"):
                    name = line["satellite"]
                    break
            if not name and pos and pos_to_names.get(pos):
                name = pos_to_names[pos].most_common(1)[0][0]
            if not name:
                continue
            item = dict(sat)
            item["satellite"] = name
            item["position"] = pos
            item["frequency"] = sat.get("frequency_mhz", sat.get("frequency"))
            cat.add_line(row, item, "channel_sat_map:dropped_transponders", sources)

    # 3) sat_frequencies: كل قناة على كل ترانسپوندر في التقاط الملك أوف سات
    name_keys = list(cat.by_key.keys())
    for tp in tps.get("transponders") or []:
        if not isinstance(tp, dict):
            continue
        tp_channels = tp.get("channels") or []
        if not isinstance(tp_channels, list):
            continue
        for ch in tp_channels:
            if not isinstance(ch, dict):
                continue
            cname = text(ch.get("name"))
            if not cname:
                continue
            row = cat.find(None, (cname,))
            if row is None:
                k = nkey(cname)
                if len(k) >= 4:
                    close = difflib.get_close_matches(k, name_keys, n=3, cutoff=0.93)
                    if len(set(close)) == 1 and close:
                        row = cat.by_key.get(close[0])
            if row is None:
                continue
            cat.add_line(
                row,
                {
                    "satellite": tp.get("satellite"),
                    "position": tp.get("position"),
                    "frequency": tp.get("frequency_mhz"),
                    "polarity": tp.get("polarity"),
                    "symbol_rate": tp.get("symbol_rate_ksps"),
                    "fec": tp.get("fec"),
                    "standard": tp.get("standard"),
                    "encryption": (tp.get("encryption") or [None])[0]
                    if isinstance(tp.get("encryption"), list)
                    else tp.get("encryption"),
                    "service_name": cname,
                    "transponder_id": tp.get("id"),
                    "verified": False,
                    "sources": evidence_list(tp.get("source")) + [f"sat_frequencies:{cname}"],
                },
                "sat_frequencies",
                None,
            )

    # 4) match_channels: سطور الأقمار اللي على مستوى المباراة بتتوزّع على قنوات الماتش
    mc_index = collections.defaultdict(list)
    for m in mc.get("matches") or []:
        if not isinstance(m, dict):
            continue
        date = text(m.get("date"))
        time = text(m.get("kickoff_gmt"))
        home, away = nkey(m.get("home")), nkey(m.get("away"))
        if home and away:
            mc_index[(date, time, home, away)].append(m)

    def mc_rows_for(fixture):
        home = nkey(fixture.get("home_ar")) or nkey(fixture.get("home"))
        away = nkey(fixture.get("away_ar")) or nkey(fixture.get("away"))
        moment = None
        try:
            raw = str(fixture.get("kickoff") or fixture.get("kickoff_utc") or "").replace("Z", "+00:00")
            moment = dt.datetime.fromisoformat(raw)
            if moment.tzinfo is None:
                moment = moment.replace(tzinfo=dt.timezone.utc)
            moment = moment.astimezone(dt.timezone.utc)
        except Exception:  # noqa: BLE001
            pass
        date = moment.date().isoformat() if moment else None
        time = moment.strftime("%H:%M") if moment else None
        found = []
        for key in ((date, time, home, away), (date, None, home, away), (None, time, home, away)):
            found = mc_index.get(key) or []
            if found:
                break
        if not found:
            # fuzzy by teams + date
            for (kd, kt, kh, ka), rows in mc_index.items():
                if date and kd and kd != date:
                    continue
                if (difflib.SequenceMatcher(None, home, kh).ratio() >= 0.9
                        and difflib.SequenceMatcher(None, away, ka).ratio() >= 0.9):
                    found.extend(rows)
        return found

    def pair_channel_row(pair):
        if not isinstance(pair, dict):
            return None
        cid = text(pair.get("channel_id"))
        names = (
            pair.get("channel"),
            pair.get("channel_ledger_name"),
            *(pair.get("channel_aliases") or []),
        )
        return cat.find(cid, names)

    # 5) match_satellite: القنوات اللي في الوركر بأقمارها (المتحققة وغير المتحققة)
    ms_by_match = {}
    for m in ms.get("matches") or []:
        if not isinstance(m, dict):
            continue
        kickoff = text(m.get("kickoff_utc")) or ""
        key = (kickoff[:10] if kickoff else None, kickoff[11:16] if len(kickoff) >= 16 else None,
               nkey(m.get("home")), nkey(m.get("away")))
        ms_by_match[key] = m

    def ms_for(fixture):
        home = nkey(fixture.get("home_ar")) or nkey(fixture.get("home"))
        away = nkey(fixture.get("away_ar")) or nkey(fixture.get("away"))
        moment = None
        try:
            raw = str(fixture.get("kickoff") or "").replace("Z", "+00:00")
            moment = dt.datetime.fromisoformat(raw).astimezone(dt.timezone.utc)
        except Exception:  # noqa: BLE001
            pass
        date = moment.date().isoformat() if moment else None
        time = moment.strftime("%H:%M") if moment else None
        for key in ((date, time, home, away), (date, None, home, away), (None, time, home, away)):
            if key in ms_by_match:
                return ms_by_match[key]
        return None

    def attach_match_level(fixture, mc_rows, ms_row=None):
        pairs = []
        for m in mc_rows:
            pairs.extend(m.get("pairs") or [])
        rows = []
        for pair in pairs:
            row = pair_channel_row(pair)
            if row is not None:
                rows.append(row)
        # سطور match_channels
        for m in mc_rows:
            for sat in m.get("satellites") or []:
                if not isinstance(sat, dict):
                    continue
                item = dict(sat)
                for row in rows:
                    cat.add_line(row, item, "match_channels", sat.get("sources"))
        if isinstance(ms_row, dict):
            groups = [
                ms_row.get("broadcasters") or [],
                ms_row.get("confirmed") or [],
                ms_row.get("unconfirmed") or [],
            ]
            for group in groups:
                for broadcaster in group:
                    if not isinstance(broadcaster, dict):
                        continue
                    names = (
                        broadcaster.get("channel_display"),
                        broadcaster.get("channel"),
                        broadcaster.get("channel_raw"),
                    )
                    row = cat.find(None, names)
                    if row is None:
                        continue
                    for sat in broadcaster.get("satellites") or []:
                        if isinstance(sat, dict):
                            cat.add_line(row, sat, "match_satellite", broadcaster.get("sources"))
                    for sat in broadcaster.get("satellites_unverified") or []:
                        if not isinstance(sat, dict):
                            continue
                        tp = sat.get("tp") or ""
                        m = re.search(r"(\d{4,5}(?:\.\d+)?)\s*([HVLRhvlr]?)\s*(\d{4,5})?", tp)
                        if not m:
                            continue
                        item = {
                            "satellite": sat.get("sat"),
                            "position": parse_position(sat.get("sat")),
                            "frequency": num(m.group(1)),
                            "polarity": (m.group(2) or "").upper() or None,
                            "symbol_rate": int(float(m.group(3))) if m.group(3) else None,
                            "verified": False,
                        }
                        cat.add_line(row, item, "match_satellite:unverified", broadcaster.get("sources"))
        return rows

    # نمر على كل مباريات match_channels ونربطها بالكتالوج ونضيف أقمارها
    fixtures_doc = None
    fixtures_path = fixtures_path or (data_dir / "fixtures.json")
    try:
        fixtures_doc = json.loads(fixtures_path.read_text(encoding="utf-8"))
    except Exception:  # noqa: BLE001
        fixtures_doc = None
    for m in mc.get("matches") or []:
        if not isinstance(m, dict):
            continue
        pairs = m.get("pairs") or []
        rows = []
        for pair in pairs:
            row = pair_channel_row(pair)
            if row is not None:
                rows.append(row)
        for sat in m.get("satellites") or []:
            if isinstance(sat, dict):
                for row in rows:
                    cat.add_line(row, sat, "match_channels", sat.get("sources"))
    for m in ms.get("matches") or []:
        if not isinstance(m, dict):
            continue
        for group_name in ("broadcasters", "confirmed", "unconfirmed"):
            for broadcaster in m.get(group_name) or []:
                if not isinstance(broadcaster, dict):
                    continue
                names = (
                    broadcaster.get("channel_display"),
                    broadcaster.get("channel"),
                    broadcaster.get("channel_raw"),
                )
                row = cat.find(None, names)
                if row is None:
                    continue
                for sat in broadcaster.get("satellites") or []:
                    if isinstance(sat, dict):
                        cat.add_line(row, sat, "match_satellite", broadcaster.get("sources"))
                for sat in broadcaster.get("satellites_unverified") or []:
                    if not isinstance(sat, dict):
                        continue
                    m2 = re.search(r"(\d{4,5}(?:\.\d+)?)\s*([HVLRhvlr]?)\s*(\d{4,5})?", sat.get("tp") or "")
                    if not m2:
                        continue
                    cat.add_line(
                        row,
                        {
                            "satellite": sat.get("sat"),
                            "position": parse_position(sat.get("sat")),
                            "frequency": num(m2.group(1)),
                            "polarity": (m2.group(2) or "").upper() or None,
                            "symbol_rate": int(float(m2.group(3))) if m2.group(3) else None,
                            "verified": False,
                        },
                        "match_satellite:unverified",
                        broadcaster.get("sources"),
                    )

    # ترتيب السطور: الأساسي الأول ثم القمر ثم التردد + ترتيب أساسي لو مفيش ولا واحد
    for row in cat.rows:
        lines = row.get("satellites") or []
        lines.sort(key=lambda s: (
            0 if s.get("primary") else 1,
            (s.get("satellite") or "").lower(),
            float(s.get("frequency") or 0),
            (s.get("polarity") or ""),
        ))
        if lines and not any(s.get("primary") for s in lines):
            lines[0]["primary"] = True
        # مصادر على مستوى القناة + مصدر لكل حقل
        srcs = set(x for x in (row.get("sources") or []) if isinstance(x, str))
        for line in lines:
            for tag in (line.get("source") or "").split("+"):
                if tag:
                    srcs.add(tag)
        row["sources"] = sorted(srcs)
        row["source"] = " + ".join(row["sources"])
        row["field_sources"] = {
            "name_ar": "channels_frequencies/channel_sat_map",
            "name_en": "channels_frequencies/channel_sat_map",
            "platform": "channels_frequencies/channel_sat_map",
            "kind": "channels_frequencies/channel_sat_map",
            "satellites": " + ".join(
                sorted({tag for line in lines for tag in (line.get("source") or "").split("+") if tag})
            ),
            "satellites.fields": "source+sources على كل سطر قمر",
        }

    # تحديث fixtures: كل قناة ماتش تاخد كل أقمارها من الكتالوج + أقمار match_channels/match_satellite
    if isinstance(fixtures_doc, dict):
        match_entries = fixtures_doc.get("matches")
        arrays = [match_entries] if isinstance(match_entries, list) else []
        results_list = fixtures_doc.get("results")
        if isinstance(results_list, list):
            arrays.append(results_list)
        for arr in arrays:
            for entry in arr:
                if not isinstance(entry, dict):
                    continue
                mc_rows = mc_rows_for(entry)
                ms_row = ms_for(entry)
                match_sats = []
                for m in mc_rows:
                    match_sats.extend(s for s in (m.get("satellites") or []) if isinstance(s, dict))
                current_channels = entry.get("channels")
                if not isinstance(current_channels, list):
                    continue
                for ch in current_channels:
                    if not isinstance(ch, dict):
                        continue
                    row = cat.find(text(ch.get("channel_id")), (
                        ch.get("name"), ch.get("name_ar"), ch.get("name_en"),
                    ))
                    sats = []
                    seen = set()

                    def push_sat(item, source):
                        if not isinstance(item, dict):
                            return
                        sname, pos = canonical_satellite(
                            item.get("satellite") or item.get("sat"), item.get("position")
                        )
                        freq = num(item.get("frequency", item.get("frequency_mhz")))
                        pol = (text(item.get("polarity")) or "").upper() or None
                        def same_sat_line(prev):
                            psat = (prev.get("satellite") or "").lower()
                            if psat != (sname or "").lower():
                                return False
                            pfreq = nicenum(prev.get("frequency"))
                            ppol = (prev.get("polarity") or "").upper() or None
                            if pfreq == nicenum(freq) and ppol == pol:
                                return True
                            if pfreq is None and nicenum(freq) is not None and (ppol is None or ppol == pol):
                                return True
                            if nicenum(freq) is None and pfreq is not None and (pol is None or pol == ppol):
                                return False
                            return False
                        existing_line = next((p for p in sats if same_sat_line(p)), None)
                        if existing_line is not None:
                            for field in ("symbol_rate", "fec", "standard", "encryption", "service_name", "transponder_id", "frequency", "polarity"):
                                if not existing_line.get(field) and item.get(field) is not None and item.get(field) != "":
                                    existing_line[field] = item.get(field)
                            if not existing_line.get("tp") and item.get("tp"):
                                existing_line["tp"] = item.get("tp")
                            old = existing_line.get("source") or ""
                            if source and source not in old.split("+"):
                                existing_line["source"] = (old + "+" + source) if old else source
                            return
                        out = {k: v for k, v in item.items() if k not in ("sources",)}
                        out["satellite"] = sname or item.get("satellite")
                        out["position"] = pos or item.get("position")
                        out["frequency"] = freq
                        out["polarity"] = pol
                        out["source"] = source
                        out["sources"] = sorted(set(
                            evidence_list(item.get("sources"))
                            + (["fixtures.json"] if source != "channels.json" else ["channels.json"])
                        ))
                        if out.get("tp") is None and freq is not None:
                            tp_parts = [f"{fmt_num(freq)}"]
                            if pol:
                                tp_parts.append(pol)
                            sr = item.get("symbol_rate")
                            if sr:
                                tp_parts.append(str(int(float(sr))) if float(sr).is_integer() else str(sr))
                            out["tp"] = " ".join(tp_parts)
                        sats.append(out)

                    existing_sats = ch.get("satellites") or []
                    for item in existing_sats:
                        if isinstance(item, dict):
                            item.setdefault("source", "fixtures.json")
                            push_sat(item, item.get("source"))
                    if isinstance(row, dict):
                        for line in row.get("satellites") or []:
                            push_sat(line, "channels.json")
                    # سطور match_channels على مستوى المباراة
                    if match_sats and len(current_channels) == 1:
                        for item in match_sats:
                            push_sat(item, "match_channels")
                    elif match_sats:
                        for item in match_sats:
                            push_sat(item, "match_channels") if row is not None and is_primary_pair(mc_rows, ch, row) else None
                    ch["satellites"] = sats
                    if sats:
                        srcs = set(x for x in (ch.get("sources") or []) if isinstance(x, str))
                        for line in sats:
                            for tag in (line.get("source") or "").split("+"):
                                if tag:
                                    srcs.add(tag)
                        ch["sources"] = sorted(srcs)
                        ch["source"] = " + ".join(ch["sources"])
                    # field_sources للقناة
                    ch["field_sources"] = {
                        "name": "fixtures.json/worker",
                        "satellites": "channels.json + match_channels + fixtures.json",
                        "satellites.fields": "source+sources على كل سطر قمر",
                    }
                # أقمار على مستوى المباراة: نضم كل أقمار القنوات
                flat = []
                fseen = set()
                for ch in current_channels:
                    if not isinstance(ch, dict):
                        continue
                    for sat in ch.get("satellites") or []:
                        key = (
                            (sat.get("satellite") or "").lower(),
                            norm_position(sat.get("position")) or "",
                            nicenum(sat.get("frequency")),
                            (sat.get("polarity") or "").upper() or None,
                        )
                        if key in fseen:
                            continue
                        fseen.add(key)
                        sname = sat.get("satellite") or ""
                        pos = sat.get("position") or ""
                        sat_label = (sname + (" " + pos if pos else "")).strip()
                        freq = sat.get("frequency")
                        tp_parts = []
                        if freq is not None:
                            tp_parts.append(fmt_num(freq))
                        if sat.get("polarity"):
                            tp_parts.append(str(sat["polarity"]))
                        if sat.get("symbol_rate"):
                            tp_parts.append(str(sat["symbol_rate"]))
                        if sat.get("tp") and not tp_parts:
                            tp_parts.append(str(sat["tp"]))
                        flat.append({
                            "sat": sat_label,
                            "tp": " ".join(tp_parts) if tp_parts else sat.get("tp"),
                            "satellite": sname,
                            "position": pos,
                            "frequency": freq,
                            "polarity": sat.get("polarity"),
                            "symbol_rate": sat.get("symbol_rate"),
                            "fec": sat.get("fec"),
                            "standard": sat.get("standard"),
                            "source": sat.get("source"),
                        })
                existing_flat = entry.get("satellites") or []
                merged_flat = []
                fkeys = set()
                for item in existing_flat:
                    if isinstance(item, dict):
                        sname, pos = canonical_satellite(item.get("satellite") or item.get("sat") or item.get("name"), item.get("position"))
                        key = ((sname or "").lower(), norm_position(pos) or "", nicenum(item.get("frequency")), (item.get("polarity") or "").upper() or None)
                        if key not in fkeys:
                            fkeys.add(key)
                            item.setdefault("source", "fixtures.json")
                            merged_flat.append(item)
                    elif isinstance(item, str) and item:
                        merged_flat.append({"sat": item, "tp": None, "source": "fixtures.json"})
                for item in flat:
                    if item.pop("_key", None):
                        pass
                    key = ((item.get("satellite") or "").lower(), norm_position(item.get("position")) or "", nicenum(item.get("frequency")), (item.get("polarity") or "").upper() or None)
                    if key not in fkeys:
                        fkeys.add(key)
                        merged_flat.append(item)
                if merged_flat:
                    entry["satellites"] = merged_flat
                    entry["satellites_source"] = "channels.json + match_channels + fixtures.json"
        entry_fs = fixtures_doc.setdefault("field_sources", {})
        entry_fs["channels.satellites"] = "channels.json + match_channels + fixtures.json"
        entry_fs["channels.satellites.source"] = "source على كل سطر قمر"
        entry_fs["satellites.source"] = "channels.json + match_channels + fixtures.json"
        fixtures_path.write_text(json.dumps(fixtures_doc, ensure_ascii=False, indent=2) + "\n", encoding="utf-8")

    # إعادة بناء الكتالوج + الفهرس + النسخة المختصرة + التقارير
    after = summarize(payload)
    satellite_rows = {}
    for row in cat.rows:
        for line in row.get("satellites") or []:
            name = line.get("satellite")
            if not name:
                continue
            key = (name, line.get("position"))
            bucket = satellite_rows.setdefault(
                key, {"satellite": name, "position": line.get("position"), "channels": 0}
            )
            bucket["channels"] += 1
    meta_entries = sats_meta.get("satellites") if isinstance(sats_meta, dict) else None
    for entry in meta_entries or []:
        if not isinstance(entry, dict):
            continue
        name, pos = canonical_satellite(entry.get("name"), entry.get("position"))
        key = (name, norm_position(pos))
        bucket = satellite_rows.setdefault(key, {"satellite": name, "position": pos, "channels": 0})
        if entry.get("name_ar"):
            bucket["name_ar"] = text(entry.get("name_ar"))
        if entry.get("id"):
            bucket["satellite_id"] = text(entry.get("id"))

    generated = dt.datetime.now(dt.timezone.utc).replace(microsecond=0).isoformat().replace("+00:00", "Z")
    counts = collections.Counter()
    for row in cat.rows:
        counts["channels"] += 1
        if row.get("satellites"):
            counts["with_frequency"] += 1
            counts["frequency_lines"] += len(row["satellites"])
        if row.get("app_only"):
            counts["app_only"] += 1
        if row.get("kind"):
            counts[f"kind_{row['kind']}"] += 1
    payload["generated_at_utc"] = generated
    payload["counts"] = dict(counts)
    payload["field_sources"] = {
        "schema": "scripts/complete_satellites.py",
        "channels.name_ar": "channels_frequencies + channel_sat_map",
        "channels.name_en": "channels_frequencies + channel_sat_map",
        "channels.aliases": "channels_frequencies + channel_sat_map",
        "channels.satellites": "channels_frequencies + channel_sat_map + match_channels + match_satellite + sat_frequencies",
        "channels.satellites.line": "كل سطر قمر عليه source و sources — مفيش قيمة مخمّنة",
        "satellites": "satellites.json + كل سطور القنوات",
    }
    payload["satellites"] = sorted(
        satellite_rows.values(), key=lambda s: (s.get("position") or "", s.get("satellite") or "")
    )
    payload["source"] = (
        "madrid-live worker: channels_frequencies.json + channel_sat_map.json + "
        "sat_frequencies.json + satellites.json + match_channels.json + match_satellite.json"
    )
    payload["note"] = (
        "صف واحد لكل قناة، وكل سطر قمر عليه source (المصدر) و sources (الأدلة) — "
        "كل الأقمار المتاحة لكل قناة من كل المصادر من غير حذف ولا تكرار. "
        "الحقل الناقص null مش مخمّن."
    )
    channels_path.write_text(json.dumps(payload, ensure_ascii=False, indent=2) + "\n", encoding="utf-8")

    index_channels = {}
    by_name = {}
    for row in cat.rows:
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
    index_payload = {
        "schema": "saqoula-channels-index/1",
        "generated_at_utc": generated,
        "note": "خريطة اسم القناة → كل أقمارها وتردداتها. كل سطر عليه source و sources.",
        "counts": {"channels": len(index_channels), "names": len(by_name)},
        "channels": index_channels,
        "by_name": by_name,
    }
    index_path.write_text(json.dumps(index_payload, ensure_ascii=False, indent=2) + "\n", encoding="utf-8")

    ui_rows = []
    for row in cat.rows:
        lines = row.get("satellites") or []
        primary = next((l for l in lines if l.get("primary")), lines[0] if lines else {})
        freq = primary.get("frequency")
        freq_text = None
        if freq is not None:
            freq_text = " ".join(
                x for x in [
                    fmt_num(freq),
                    primary.get("polarity") or "",
                    str(primary.get("symbol_rate")) if primary.get("symbol_rate") else "",
                ] if x
            )
        ui_rows.append({
            "i": row.get("channel_id"),
            "a": row.get("name_ar") or row.get("name_en") or row.get("channel_id"),
            "e": row.get("name_en"),
            "s": primary.get("satellite"),
            "f": freq_text,
            "st": primary.get("standard"),
            "c": primary.get("encryption"),
            "x": bool(row.get("app_only")),
            "n": len(lines),
        })
    ui_payload = {
        "schema": "saqoula-channels-ui/1",
        "generated_at_utc": generated,
        "note": "النسخة المختصرة fallback — كل قناة معاها عدد سطور أقمارها في n.",
        "count": len(ui_rows),
        "channels": ui_rows,
    }
    ui_path.write_text(json.dumps(ui_payload, ensure_ascii=False, indent=2) + "\n", encoding="utf-8")

    # تحديث تقرير الكتالوج
    try:
        report = json.loads(report_path.read_text(encoding="utf-8"))
    except Exception:  # noqa: BLE001
        report = {}
    report["generated_at_utc"] = generated
    report["catalog"] = dict(counts)
    report["satellites_covered"] = len([s for s in satellite_rows.values() if s.get("channels")])
    report["satellites_completed"] = {
        "before": {k: before[k] for k in ("channels", "with_satellites", "satellite_lines", "distinct_satellites")},
        "after": {k: after[k] for k in ("channels", "with_satellites", "satellite_lines", "distinct_satellites")},
        "sources": ["channels_frequencies", "channel_sat_map", "match_channels", "match_satellite", "sat_frequencies", "satellites"],
        "note": "كل سطر قمر عليه source و sources؛ مفيش حذف لسطر موجود ولا اختراع قيمة.",
    }
    report_path.write_text(json.dumps(report, ensure_ascii=False, indent=2) + "\n", encoding="utf-8")

    sat_report = {
        "generated_at_utc": generated,
        "before": before,
        "after": after,
        "added_lines": after["satellite_lines"] - before["satellite_lines"],
        "added_satellites": sorted(set(after["satellites"]) - set(before["satellites"])),
        "lines_by_source": dict(collections.Counter(
            tag
            for row in cat.rows
            for line in (row.get("satellites") or [])
            for tag in (line.get("source") or "").split("+")
            if tag
        )),
        "field_sources": payload["field_sources"],
    }
    sat_report_path.write_text(json.dumps(sat_report, ensure_ascii=False, indent=2) + "\n", encoding="utf-8")
    return sat_report


def fmt_num(value):
    try:
        v = float(value)
    except (TypeError, ValueError):
        return str(value)
    return str(int(v)) if v.is_integer() else str(v)


def is_primary_pair(mc_rows, channel, row):
    for m in mc_rows:
        pairs = m.get("pairs") or []
        if not pairs:
            continue
        first = pairs[0]
        cid = text(first.get("channel_id")) if isinstance(first, dict) else None
        name = text(first.get("channel")) if isinstance(first, dict) else None
        if cid and cid == text(row.get("channel_id")):
            return True
        if name and nkey(name) in {nkey(channel.get("name")), nkey(channel.get("name_ar"))}:
            return True
    return False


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
    print(json.dumps({k: report[k] for k in ("before", "after", "added_lines", "added_satellites", "lines_by_source")}, ensure_ascii=False))
    return 0


if __name__ == "__main__":
    raise SystemExit(main())
