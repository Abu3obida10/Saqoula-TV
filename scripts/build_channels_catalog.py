#!/usr/bin/env python3
"""جدول القنوات الكامل: قناة → أقمارها وتردداتها، ولكل مباراة كل قنواتها.

المصدر: وركر madrid-live (بيانات فقط) — channels_frequencies.json وchannel_sat_map.json
وsat_frequencies.json وsatellites.json وmatch_channels.json وmatch_satellite.json.

المخرجات:
  docs/data/channels.json        جدول القنوات الكامل (عربي/إنجليزي، القمر، التردد،
                                 القطبية، معدل الرمز، FEC، معرّف القناة)
  docs/data/channels_index.json  خريطة «اسم القناة → أقمارها وتردداتها»
  docs/data/fixtures.json        channels[] لكل مباراة (كل القنوات مش واحدة) + satellites[]
  docs/data/channels_catalog_report.json  الأرقام وسبب كل مباراة لسه من غير قناة

قواعد ثابتة:
  - ممنوع اختراع قيمة: كل قمر وتردد ومعدل رمز جاي من المصدر بنصه، والناقص بيفضل null.
  - مطابقة اسم قناة أو اسم فريق مش مؤكدة ومش وحيدة = مفيش قيمة (مش تخمين).
  - السكربت بيضيف بس؛ أي حقل متسجل قبل كده في fixtures.json بيفضل زي ما هو.
"""

from __future__ import annotations

import argparse
import collections
import datetime as dt
import difflib
import json
import os
import pathlib
import re
import sys
import unicodedata
import urllib.request

DATA_DIR = pathlib.Path(__file__).resolve().parent.parent / "docs" / "data"
FIXTURES_PATH = DATA_DIR / "fixtures.json"
CHANNELS_PATH = DATA_DIR / "channels.json"
INDEX_PATH = DATA_DIR / "channels_index.json"
REPORT_PATH = DATA_DIR / "channels_catalog_report.json"

WORKER = os.environ.get(
    "MADRID_WORKER_BASE", "https://madrid-live.mostafahassan1582000.workers.dev"
)
FILES = {
    "channels_frequencies": "channels_frequencies.json",
    "channel_sat_map": "channel_sat_map.json",
    "sat_frequencies": "sat_frequencies.json",
    "satellites": "satellites.json",
    "match_channels": "match_channels.json",
    "match_satellite": "match_satellite.json",
}

UA = "SaqoulaTV-data/1.0 (+github actions)"
CLEAN_NULLS = {"unknown", "n/a", "na", "-", "none", "null"}
DIACRITICS_RE = re.compile(r"[\u064B-\u0652\u0670]")
HD_RE = re.compile(r"(?<![a-z])(uhd|hd|4k|fhd)(?![a-z])")
NON_WORD_RE = re.compile(r"[^0-9a-z\u0600-\u06FF]+")
PLATFORM_PREFIX_RE = re.compile(r"^(?:منصة|منصه|mbc|شاهد)\s+", re.I)


# ------------------------------------------------------------------ helpers


def fetch_json(name: str, from_dir: str | None) -> tuple[object | None, str | None]:
    if from_dir:
        try:
            return json.loads((pathlib.Path(from_dir) / name).read_text(encoding="utf-8")), None
        except Exception as error:  # noqa: BLE001
            return None, f"{type(error).__name__}: {error}"
    url = f"{WORKER}/v1/file/{name}"
    try:
        request = urllib.request.Request(url, headers={"User-Agent": UA})
        with urllib.request.urlopen(request, timeout=90) as response:
            return json.loads(response.read().decode("utf-8")), None
    except Exception as error:  # noqa: BLE001
        return None, f"{type(error).__name__}: {error}"


def nkey(value: object) -> str:
    """مفتاح مقارنة أسماء: من غير تشكيل ولا تطويل ولا مسافات، والهمزات متوحدة."""
    text_value = unicodedata.normalize("NFKC", str(value or "")).lower()
    text_value = re.sub(r"\u0640+", "", text_value)
    text_value = DIACRITICS_RE.sub("", text_value)
    for old, new in (("أ", "ا"), ("إ", "ا"), ("آ", "ا"), ("ى", "ي"), ("ة", "ه")):
        text_value = text_value.replace(old, new)
    text_value = HD_RE.sub(" ", text_value)
    return NON_WORD_RE.sub("", text_value)


def alias_keys(name: str) -> list[str]:
    """مفاتيح تجريب للاسم: نفسه، وبعد شيل بادئة المنصة (منصة شاهد / MBC شاهد)."""
    keys = [nkey(name)]
    stripped = PLATFORM_PREFIX_RE.sub("", str(name or "").strip())
    if stripped and stripped != name:
        keys.append(nkey(stripped))
    return [key for key in dict.fromkeys(keys) if key]


def num(value: object, digits: int = 1) -> float | None:
    try:
        return round(float(value), digits)  # type: ignore[arg-type]
    except (TypeError, ValueError):
        return None


def text(value: object) -> str | None:
    if not isinstance(value, str):
        return None
    cleaned = re.sub(r"\s+", " ", value).strip()
    return cleaned or None


def clean(value: object) -> object:
    """قيمة المصدر بعد تنضيفها: النص الفاضي أو «unknown» بيبقى null مش قيمة."""
    if isinstance(value, str):
        cleaned = re.sub(r"\s+", " ", value).strip()
        if not cleaned or cleaned.lower() in CLEAN_NULLS:
            return None
        return cleaned
    return value


def parse_top(value: object) -> dict | None:
    """'10810 H 27500' → تردد/قطبية/معدل رمز."""
    if not isinstance(value, str):
        return None
    match = re.search(r"(\d{4,5}(?:\.\d+)?)\s*([HVLR])\s*(\d{4,5})?", value, re.I)
    if not match:
        return None
    return {
        "frequency": num(match.group(1)),
        "polarity": match.group(2).upper(),
        "symbol_rate": int(match.group(3)) if match.group(3) else None,
    }


TP_RE = re.compile(r"(\d{4,5}(?:\.\d+)?)\s*([HVLhvlRr]?)\s*(\d{4,5})?")
FEC_RE = re.compile(r"\b(\d/\d)\b")
MOD_RE = re.compile(r"(?i)\b(DVB-S2X|DVB-S2|DVB-S|8PSK|QPSK|16APSK|32APSK|HEVC|H\.?265)\b")


def parse_tp_text(raw):
    text = (raw or "").strip()
    out = {"frequency": None, "polarity": None, "symbol_rate": None, "fec": None, "modulation": None}
    if not text:
        return out
    found = TP_RE.search(text)
    if found:
        try:
            out["frequency"] = float(found.group(1))
        except ValueError:
            out["frequency"] = None
        out["polarity"] = (found.group(2) or "").strip().upper() or None
        sr = found.group(3)
        if sr:
            try:
                out["symbol_rate"] = int(float(sr))
            except ValueError:
                out["symbol_rate"] = None
    fec = FEC_RE.search(text)
    if fec:
        out["fec"] = fec.group(1)
    mod = MOD_RE.search(text)
    if mod:
        out["modulation"] = mod.group(1).upper().replace("H.265", "HEVC")
    return out


def parse_position(value: object) -> str | None:
    if not isinstance(value, str):
        return None
    match = re.search(r"(\d{1,3}(?:\.\d+)?)\s*([EW])\b", value, re.I)
    return f"{num(match.group(1), 1)}{match.group(2).upper()}" if match else None


# ------------------------------------------------------------------ catalog


def empty_row(channel_id: str) -> dict:
    return {
        "channel_id": channel_id,
        "name_ar": None,
        "name_en": None,
        "platform": None,
        "kind": None,
        "app_only": False,
        "in_our_data": False,
        "aliases": [],
        "satellites": [],
        "sources": [],
    }


def same_line(existing: dict, name: str | None, position: str | None, frequency: float, polarity: str | None) -> bool:
    """نفس سطر القمر: نفس الموضع/القمر ونفس التردد (بفارق تدوير 0.6 ميجا) ونفس القطبية."""
    if (existing.get("polarity") or "").upper() != (polarity or "").upper():
        return False
    if abs((existing.get("frequency") or 0) - frequency) > 0.6:
        return False
    existing_place = {existing.get("satellite"), existing.get("position")} - {None, ""}
    place = {name, position} - {None, ""}
    if not existing_place or not place:
        return not existing_place and not place
    return bool(existing_place & place)


def add_satellite(row: dict, sat: dict) -> None:
    """سطر قمر على القناة: سطر واحد لكل (قمر/موضع + تردد + قطبية)."""
    frequency = num(sat.get("frequency"))
    if frequency is None:
        return
    position = sat.get("position") or None
    name = sat.get("satellite") or None
    if not name and not position:
        return
    polarity = (sat.get("polarity") or "").upper() or None
    for existing in row["satellites"]:
        if same_line(existing, name, position, frequency, polarity):
            for field in ("symbol_rate", "fec", "transponder_id", "satellite", "position", "encryption", "service_name"):
                if not existing.get(field) and sat.get(field):
                    existing[field] = sat.get(field)
            return
    row["satellites"].append(
        {
            "satellite": name,
            "position": position,
            "frequency": frequency,
            "polarity": polarity,
            "symbol_rate": sat.get("symbol_rate"),
            "fec": sat.get("fec"),
            "standard": clean(sat.get("standard")),
            "encryption": clean(sat.get("encryption")),
            "service_name": clean(sat.get("service_name")),
            "transponder_id": sat.get("transponder_id"),
            "primary": bool(sat.get("primary")),
            "verified": sat.get("verified", True),
        }
    )


def build_catalog(cf: dict | None, csm: dict | None, tps: dict | None) -> tuple[dict, dict]:
    rows: dict[str, dict] = {}
    name_to_id: dict[str, str] = {}

    transponder_by_id: dict[str, dict] = {}
    transponder_by_freq: dict[tuple, dict] = {}
    for tp in (tps or {}).get("transponders") or []:
        if not isinstance(tp, dict):
            continue
        tp_id = text(tp.get("id"))
        if tp_id:
            transponder_by_id[tp_id] = tp
        if num(tp.get("frequency_mhz")) is not None:
            transponder_by_freq[
                (
                    parse_position(tp.get("position")) or "",
                    num(tp.get("frequency_mhz")),
                    (tp.get("polarity") or "").upper(),
                )
            ] = tp

    def norm_sat(sat: dict) -> dict:
        tp = transponder_by_id.get(sat.get("transponder_id") or "")
        if tp is None:
            tp = transponder_by_freq.get(
                (
                    parse_position(sat.get("position")) or "",
                    num(sat.get("frequency", sat.get("frequency_mhz"))),
                    (sat.get("polarity") or "").upper(),
                )
            ) or {}
        encryption = sat.get("encryption")
        if isinstance(encryption, list):
            encryption = encryption[0] if encryption else None
        return {
            "satellite": clean(text(sat.get("satellite")) or text(tp.get("satellite"))),
            "position": clean(text(sat.get("position")) or text(tp.get("position"))),
            "frequency": num(sat.get("frequency", sat.get("frequency_mhz"))),
            "polarity": (sat.get("polarity") or tp.get("polarity") or None),
            "symbol_rate": sat.get("symbol_rate")
            or sat.get("symbol_rate_ks")
            or sat.get("symbol_rate_ksps")
            or tp.get("symbol_rate_ksps"),
            "fec": sat.get("fec") or tp.get("fec"),
            "standard": sat.get("system") or tp.get("standard"),
            "encryption": clean(encryption),
            "service_name": clean(text(sat.get("service_name"))),
            "transponder_id": text(sat.get("transponder_id")) or text(tp.get("id")),
            "primary": bool(sat.get("primary_line", sat.get("is_default"))),
        }

    # 1) channels_frequencies: الاسم العربي ومعرّف القناة وأسطر الترددات الموثقة
    for channel in (cf or {}).get("channels") or []:
        if not isinstance(channel, dict) or channel.get("merged_into"):
            continue
        channel_id = text(channel.get("channel_id"))
        if not channel_id:
            continue
        row = rows.setdefault(channel_id, empty_row(channel_id))
        row["sources"] = sorted(set(row["sources"]) | {"channels_frequencies"})
        row["name_ar"] = row["name_ar"] or text(channel.get("channel_ar"))
        row["name_en"] = row["name_en"] or text(channel.get("ledger_name"))
        row["platform"] = row["platform"] or text(channel.get("platform"))
        row["kind"] = row["kind"] or text(channel.get("kind"))
        row["app_only"] = row["app_only"] or bool(channel.get("app_only"))
        row["in_our_data"] = row["in_our_data"] or bool(channel.get("in_our_data"))
        for alias in [
            channel.get("channel_ar"),
            channel.get("ledger_name"),
            channel.get("platform"),
            *(channel.get("aliases_ar") or []),
            *(channel.get("search_names") or []),
        ]:
            alias = text(alias)
            if alias and alias not in row["aliases"]:
                row["aliases"].append(alias)
        for sat in channel.get("satellites") or []:
            if isinstance(sat, dict):
                normalized = norm_sat(sat)
                normalized["verified"] = str(sat.get("status") or "").lower() in {
                    "recorded",
                    "confirmed",
                    "broadcaster_confirmed",
                }
                add_satellite(row, normalized)

    # 2) channel_sat_map: أقمار لكل قناة بمعرّفها ومعرّف الترانسپوندر
    for channel in (csm or {}).get("channels") or []:
        if not isinstance(channel, dict):
            continue
        channel_id = text(channel.get("id"))
        if not channel_id:
            continue
        row = rows.setdefault(channel_id, empty_row(channel_id))
        row["sources"] = sorted(set(row["sources"]) | {"channel_sat_map"})
        row["name_en"] = row["name_en"] or text(channel.get("name"))
        row["name_ar"] = row["name_ar"] or text(channel.get("name_ar"))
        if channel.get("category") and not row["kind"]:
            row["kind"] = "tv"
        for alias in (channel.get("name"), channel.get("name_ar")):
            alias = text(alias)
            if alias and alias not in row["aliases"]:
                row["aliases"].append(alias)
        channel_status = str(channel.get("status") or "").lower()
        for sat in channel.get("satellites") or []:
            if isinstance(sat, dict):
                normalized = norm_sat(sat)
                normalized["verified"] = channel_status == "recorded"
                add_satellite(row, normalized)

    # 3) فهرس الأسماء للقنوات
    for row in rows.values():
        row["satellites"].sort(key=lambda s: (not s["primary"], s["satellite"] or "", s["frequency"]))
        for name in [row["name_ar"], row["name_en"], *row["aliases"]]:
            key = nkey(name)
            if key and key not in name_to_id:
                name_to_id[key] = row["channel_id"]
    return rows, name_to_id


def resolve_channel(name: str, name_to_id: dict) -> tuple[str | None, str]:
    for key in alias_keys(name):
        channel_id = name_to_id.get(key)
        if channel_id:
            return channel_id, "exact"
        matches = difflib.get_close_matches(key, list(name_to_id), n=5, cutoff=0.9)
        candidates = {name_to_id[match] for match in matches}
        if len(candidates) == 1:
            return candidates.pop(), "fuzzy"
        if candidates:
            return None, "ambiguous"
    return None, "none"


# ------------------------------------------------------------------ matches


def build_match_indices(mc: dict | None, ms: dict | None) -> tuple[dict, dict]:
    def index(rows: list, date_field: str, time_field: str) -> dict:
        built: dict[tuple, list[dict]] = collections.defaultdict(list)
        for row in rows:
            if not isinstance(row, dict):
                continue
            date = text(row.get(date_field))
            time = text(row.get(time_field))
            home, away = nkey(row.get("home")), nkey(row.get("away"))
            if not home or not away:
                continue
            for key in ((date, time, home, away), (date, None, home, away), (None, time, home, away)):
                built[key].append(row)
        return built

    mc_rows = [row for row in (mc or {}).get("matches") or [] if isinstance(row, dict)]
    ms_rows = []
    for row in (ms or {}).get("matches") or []:
        if not isinstance(row, dict):
            continue
        kickoff = text(row.get("kickoff_utc"))
        ms_rows.append(
            {
                **row,
                "__date": kickoff[:10] if kickoff else None,
                "__time": kickoff[11:16] if kickoff else None,
            }
        )
    return index(mc_rows, "date", "kickoff_gmt"), index(ms_rows, "__date", "__time")


def pick_one(built: dict, key: tuple) -> dict | None:
    found = built.get(key) or []
    return found[0] if len(found) == 1 else None


def find_match(entry: dict, built: dict) -> tuple[dict | None, str]:
    home, away = nkey(entry.get("home_ar")), nkey(entry.get("away_ar"))
    if not home or not away:
        home, away = nkey(entry.get("home")), nkey(entry.get("away"))
    if not home or not away:
        return None, "no_team_names"
    date = time = None
    try:
        moment = dt.datetime.fromisoformat(str(entry.get("kickoff") or entry.get("kickoff_utc")).replace("Z", "+00:00"))
        if moment.tzinfo is None:
            moment = moment.replace(tzinfo=dt.timezone.utc)
        utc = moment.astimezone(dt.timezone.utc)
        date, time = utc.date().isoformat(), utc.strftime("%H:%M")
    except (TypeError, ValueError):
        pass
    for key in ((date, time, home, away), (date, None, home, away), (None, time, home, away)):
        if key[0] is None and key[1] is None:
            continue
        row = pick_one(built, key)
        if row is not None:
            return row, "exact"
    candidates = {}
    for (row_date, _row_time, row_home, row_away), rows_found in built.items():
        if len(rows_found) != 1 or (date and row_date and row_date != date):
            continue
        if (
            difflib.SequenceMatcher(None, home, row_home).ratio() >= 0.9
            and difflib.SequenceMatcher(None, away, row_away).ratio() >= 0.9
        ):
            candidates[id(rows_found[0])] = rows_found[0]
    if len(candidates) == 1:
        return next(iter(candidates.values())), "fuzzy"
    return None, "unmatched"


def match_channels_entries(row: dict) -> list[dict]:
    out = []
    for pair in row.get("pairs") or []:
        if not isinstance(pair, dict):
            continue
        name = text(pair.get("channel"))
        if not name:
            continue
        out.append(
            {
                "name": name,
                "name_en": text(pair.get("channel_ledger_name")),
                "platform": text(pair.get("platform")),
                "commentator": text(pair.get("commentator")),
                "channel_id": text(pair.get("channel_id")),
                "kind": text(pair.get("channel_kind")),
                "satellites": [],
                "sources": pair.get("sources") or [],
            }
        )
    return out


def satellite_entries(row: dict) -> list[dict]:
    """قنوات match_satellite مع أقمارها (المتحققة وغير المتحققة بنص المصدر)."""
    out = []
    groups = [
        list(row.get("broadcasters") or []),
        list(row.get("confirmed") or []),
        list(row.get("unconfirmed") or []),
    ]
    for broadcaster in [item for group in groups for item in group]:
        if not isinstance(broadcaster, dict):
            continue
        name = text(broadcaster.get("channel_display")) or text(broadcaster.get("channel"))
        if not name:
            continue
        satellites = []
        for sat in broadcaster.get("satellites") or []:
            if isinstance(sat, dict):
                satellites.append(
                    {
                        "satellite": text(sat.get("satellite")),
                        "position": text(sat.get("position")),
                        "frequency": num(sat.get("frequency", sat.get("frequency_mhz"))),
                        "polarity": sat.get("polarity"),
                        "symbol_rate": sat.get("symbol_rate_ks") or sat.get("symbol_rate_ksps"),
                        "fec": sat.get("fec"),
                        "verified": True,
                    }
                )
        for sat in broadcaster.get("satellites_unverified") or []:
            if not isinstance(sat, dict):
                continue
            tuning = parse_top(sat.get("tp")) or {}
            satellites.append(
                {
                    "satellite": text(sat.get("sat")),
                    "position": parse_position(sat.get("sat")),
                    "frequency": tuning.get("frequency"),
                    "polarity": tuning.get("polarity"),
                    "symbol_rate": tuning.get("symbol_rate"),
                    "fec": None,
                    "verified": False,
                }
            )
        out.append(
            {
                "name": name,
                "name_en": text(broadcaster.get("channel")),
                "platform": None,
                "commentator": text(broadcaster.get("commentator_livefeed")),
                "channel_id": None,
                "kind": "app" if broadcaster.get("online_only") else None,
                "satellites": [sat for sat in satellites if sat.get("satellite") or sat.get("position")],
                "sources": broadcaster.get("sources") or [],
            }
        )
    return out


# ------------------------------------------------------------------ main


def main() -> int:
    parser = argparse.ArgumentParser()
    parser.add_argument("--from-dir", default=None, help="اقرا ملفات المصدر من فولدر محلي")
    parser.add_argument("--fixtures", default=str(FIXTURES_PATH))
    args = parser.parse_args()

    loaded: dict[str, dict | None] = {}
    errors: dict[str, str | None] = {}
    for key, name in FILES.items():
        payload, error = fetch_json(name, args.from_dir)
        loaded[key] = payload if isinstance(payload, dict) else None
        errors[key] = error or (None if loaded[key] else "not a JSON object")
        if errors[key]:
            print(f"{name}: {errors[key]}")

    rows, name_to_id = build_catalog(
        loaded["channels_frequencies"], loaded["channel_sat_map"], loaded["sat_frequencies"]
    )
    by_key, sat_by_key = build_match_indices(loaded["match_channels"], loaded["match_satellite"])

    satellite_rows: dict[tuple, dict] = {}
    for row in rows.values():
        for sat in row["satellites"]:
            key = (sat.get("satellite") or sat.get("position"), sat.get("position"))
            bucket = satellite_rows.setdefault(
                key, {"satellite": sat.get("satellite"), "position": sat.get("position"), "channels": 0}
            )
            bucket["channels"] += 1
    extra = loaded.get("satellites") or {}
    entries = extra.get("satellites") if isinstance(extra.get("satellites"), list) else None
    for entry in entries or []:
        if not isinstance(entry, dict):
            continue
        key = (text(entry.get("name")), text(entry.get("position")))
        bucket = satellite_rows.setdefault(key, {"satellite": key[0], "position": key[1], "channels": 0})
        if entry.get("name_ar"):
            bucket["name_ar"] = text(entry.get("name_ar"))
        if entry.get("id"):
            bucket["satellite_id"] = text(entry.get("id"))

    counts = collections.Counter()
    for row in rows.values():
        counts["channels"] += 1
        if row["satellites"]:
            counts["with_frequency"] += 1
            counts["frequency_lines"] += len(row["satellites"])
        if row["app_only"]:
            counts["app_only"] += 1
        if row["kind"]:
            counts[f"kind_{row['kind']}"] += 1

    generated = dt.datetime.now(dt.timezone.utc).replace(microsecond=0).isoformat().replace("+00:00", "Z")
    channels_payload = {
        "schema": "saqoula-channels/1",
        "generated_at_utc": generated,
        "source": "madrid-live worker: channels_frequencies.json + channel_sat_map.json + sat_frequencies.json + satellites.json",
        "note": "صف واحد لكل قناة. كل سطر قمر جاي من المصدر بنصه: التردد بالميجاهرتز، القطبية، معدل الرمز بالكيلو، FEC، والتشفير. الحقل الناقص null مش مخمّن. verified=false معناها السطر من مصدر واحد غير متحقق، وapp_only=true معناها منصة من غير بث قمر.",
        "counts": dict(counts),
        "satellites": sorted(
            satellite_rows.values(), key=lambda s: (s.get("position") or "", s.get("satellite") or "")
        ),
        "channels": sorted(rows.values(), key=lambda r: (r["name_ar"] or r["name_en"] or r["channel_id"])),
    }

    index_channels = {}
    by_name: dict[str, str] = {}
    for row in channels_payload["channels"]:
        index_channels[row["channel_id"]] = {
            "name_ar": row["name_ar"],
            "name_en": row["name_en"],
            "platform": row["platform"],
            "kind": row["kind"],
            "satellites": row["satellites"],
        }
        for name in [row["name_ar"], row["name_en"], *row["aliases"]]:
            key = nkey(name)
            if key:
                by_name.setdefault(key, row["channel_id"])
    index_payload = {
        "schema": "saqoula-channels-index/1",
        "generated_at_utc": generated,
        "note": "خريطة اسم القناة → كل أقمارها وتردداتها. by_name مفتاحه الاسم بعد التنضيف (من غير تشكيل ولا مسافات، والهمزات متوحدة) والقيمة معرّف القناة في channels.json.",
        "counts": {"channels": len(index_channels), "names": len(by_name)},
        "channels": index_channels,
        "by_name": by_name,
    }

    fixtures_path = pathlib.Path(args.fixtures)
    report: dict = {
        "generated_at_utc": generated,
        "sources": {name: {"ok": loaded[key] is not None, "error": errors.get(key)} for key, name in FILES.items()},
        "catalog": dict(counts),
        "satellites_covered": len([s for s in satellite_rows.values() if s.get("channels")]),
        "fixtures": {},
        "channels_resolution": {},
        "without_channel": [],
        "unresolved_channel_names": [],
    }

    try:
        fixtures = json.loads(fixtures_path.read_text(encoding="utf-8"))
    except (OSError, ValueError) as error:
        report["fixtures"] = {"error": f"fixtures.json مقروءش: {error}"}
        fixtures = None

    if isinstance(fixtures, dict) and isinstance(fixtures.get("matches"), list):
        matches = [entry for entry in fixtures["matches"] if isinstance(entry, dict)]
        resolution = collections.Counter()
        unresolved = collections.Counter()
        matched_by = collections.Counter()
        silence = collections.Counter()

        for entry in matches:
            row, how = find_match(entry, by_key)
            sat_row: dict | None = None
            if isinstance(row, dict) and row.get("pairs") is None:
                sat_row, row = row, None
            if row is None:
                found, how_sat = find_match(entry, sat_by_key)
                if found is not None:
                    sat_row, how = found, f"{how_sat}_match_satellite"
            elif entry.get("home_ar") and entry.get("away_ar"):
                sat_row, _ = find_match(entry, sat_by_key)
            matched_by[how] += 1

            merged: dict[str, dict] = {}
            own = text(entry.get("channel"))
            if own:
                merged[nkey(own)] = {
                    "name": own,
                    "name_en": text(entry.get("channel_en")),
                    "platform": text(entry.get("platform")),
                    "commentator": text(entry.get("commentator_ar")) or text(entry.get("commentator")),
                    "channel_id": None,
                    "kind": None,
                    "satellites": [sat for sat in (entry.get("satellites") or []) if isinstance(sat, dict)],
                    "sources": [],
                }

            entries: list[dict] = []
            if isinstance(row, dict):
                entries = match_channels_entries(row)
            if isinstance(sat_row, dict):
                entries = entries + satellite_entries(sat_row)

            for item in entries:
                key = nkey(item["name"])
                if not key:
                    continue
                bucket = merged.get(key)
                if bucket is None:
                    merged[key] = item
                    continue
                for field in ("commentator", "platform", "channel_id", "kind"):
                    if not bucket.get(field) and item.get(field):
                        bucket[field] = item[field]
                if len(item.get("satellites") or []) > len(bucket.get("satellites") or []):
                    bucket["satellites"] = item["satellites"]

            channels_out = []
            for item in merged.values():
                channel_id, how_resolved = resolve_channel(item["name"], name_to_id)
                resolution[how_resolved] += 1
                if channel_id is None:
                    unresolved[item["name"]] += 1
                catalog_row = rows.get(channel_id or "") or {}
                satellites = list(item.get("satellites") or [])
                if not satellites:
                    satellites = [dict(sat) for sat in catalog_row.get("satellites") or []]
                channels_out.append(
                    {
                        "name": item["name"],
                        "name_ar": catalog_row.get("name_ar") or item["name"],
                        "name_en": catalog_row.get("name_en") or item.get("name_en"),
                        "channel_id": channel_id or item.get("channel_id"),
                        "platform": item.get("platform") or catalog_row.get("platform"),
                        "commentator": item.get("commentator"),
                        "kind": item.get("kind") or catalog_row.get("kind"),
                        "satellites": satellites,
                        "sources": item.get("sources") or [],
                    }
                )
            channels_out.sort(
                key=lambda c: (
                    (c["name_ar"] or c["name"]) != own if own else True,
                    not c["satellites"],
                    c["name_ar"] or c["name"],
                )
            )

            live_channels = entry.get("livefeed_channels")
            if isinstance(live_channels, list) and live_channels:
                built = []
                for item in live_channels:
                    if not isinstance(item, dict):
                        continue
                    name = text(item.get("name"))
                    if not name:
                        continue
                    channel_id, how_live = resolve_channel(name, name_to_id)
                    resolution["livefeed:" + str(how_live)] += 1
                    catalog_row = rows.get(channel_id or "") or {}
                    sats = []
                    raw_sats = item.get("satellites") or []
                    if isinstance(raw_sats, list):
                        for sat in raw_sats:
                            if isinstance(sat, str):
                                sat = {"sat": sat, "tp": None}
                            if not isinstance(sat, dict):
                                continue
                            sat_name = text(sat.get("sat") or sat.get("satellite"))
                            tp_raw = text(sat.get("tp") or sat.get("transponder"))
                            if not sat_name and not tp_raw:
                                continue
                            tuning = parse_tp_text(tp_raw)
                            sats.append({
                                "satellite": sat_name,
                                "position": parse_position(sat_name),
                                "frequency": tuning["frequency"],
                                "polarity": tuning["polarity"],
                                "symbol_rate": tuning["symbol_rate"],
                                "fec": tuning["fec"],
                                "modulation": tuning["modulation"],
                                "tp": tp_raw,
                                "verified": True,
                            })
                    online = bool(item.get("online"))
                    built.append({
                        "name": name,
                        "name_ar": text(item.get("name_ar")) or catalog_row.get("name_ar") or name,
                        "name_en": catalog_row.get("name_en") or text(item.get("name_en")),
                        "channel_id": channel_id or catalog_row.get("channel_id"),
                        "platform": text(item.get("platform")) or catalog_row.get("platform"),
                        "commentator": text(item.get("commentator")),
                        "kind": ("app" if online else None) or catalog_row.get("kind"),
                        "online": online,
                        "satellites": sats,
                        "sources": ["live-feed.net"],
                    })
                if built:
                    channels_out = built

            entry["channels"] = channels_out
            if not entry.get("channel") and channels_out:
                entry["channel"] = channels_out[0]["name_ar"] or channels_out[0]["name"]
            if not entry.get("commentators"):
                names = [c["commentator"] for c in channels_out if c["commentator"]]
                if names:
                    entry["commentators"] = list(dict.fromkeys(names))
            if not entry.get("satellites"):
                flat = []
                seen = set()
                for channel in channels_out:
                    for sat in channel["satellites"]:
                        key = (sat.get("satellite"), sat.get("position"), sat.get("frequency"), sat.get("polarity"))
                        if key in seen:
                            continue
                        seen.add(key)
                        flat.append({k: v for k, v in sat.items() if k != "verified"})
                if flat:
                    entry["satellites"] = flat
            entry["channels_updated_at"] = generated

            if not channels_out:
                worker_pairs = len((row or {}).get("pairs") or [])
                if row is None:
                    silence["no_worker_row"] += 1
                    why = "مفيش صف للمباراة في الوركر (match_channels/match_satellite)، فمفيش قناة منشورة"
                elif worker_pairs:
                    silence["worker_pairs_without_channel"] += 1
                    why = "الوركر عنده صف بس كل pairs من غير اسم قناة"
                else:
                    silence["worker_row_without_pairs"] += 1
                    why = "الوركر عنده المباراة بس لسه منشرش قناة/معلق لها"
                report["without_channel"].append(
                    {
                        "home": entry.get("home_ar") or entry.get("home"),
                        "away": entry.get("away_ar") or entry.get("away"),
                        "kickoff": entry.get("kickoff") or entry.get("kickoff_utc"),
                        "competition": entry.get("competition_ar") or entry.get("competition"),
                        "why": why,
                    }
                )

        fixtures_source = str(fixtures.get("source") or "")
        if "madrid-live" not in fixtures_source:
            fixtures["source"] = (fixtures_source + " + " if fixtures_source else "") + "madrid-live worker (channels + satellites)"
        fixtures_path.write_text(json.dumps(fixtures, ensure_ascii=False, indent=2) + "\n", encoding="utf-8")

        with_channels = [m for m in matches if m.get("channels")]
        with_satellites = [m for m in with_channels if any(c["satellites"] for c in m["channels"])]
        report["fixtures"] = {
            "total": len(matches),
            "with_channels": len(with_channels),
            "with_satellites": len(with_satellites),
            "without_channels": len(matches) - len(with_channels),
            "channel_entries": sum(len(m["channels"]) for m in with_channels),
            "matched_by_worker": dict(matched_by),
            "without_channel_reasons": dict(silence),
        }
        report["channels_resolution"] = dict(resolution)
        report["unresolved_channel_names"] = [name for name, _ in unresolved.most_common(20)]

    CHANNELS_PATH.write_text(json.dumps(channels_payload, ensure_ascii=False, indent=2) + "\n", encoding="utf-8")
    INDEX_PATH.write_text(json.dumps(index_payload, ensure_ascii=False, indent=2) + "\n", encoding="utf-8")
    REPORT_PATH.parent.mkdir(parents=True, exist_ok=True)
    REPORT_PATH.write_text(json.dumps(report, ensure_ascii=False, indent=2) + "\n", encoding="utf-8")

    print(
        "channels: {channels} قناة • {with_frequency} ليها تردد • {frequency_lines} سطر تردد • {sats} قمر".format(
            channels=counts["channels"],
            with_frequency=counts["with_frequency"],
            frequency_lines=counts["frequency_lines"],
            sats=report["satellites_covered"],
        )
    )
    if report["fixtures"]:
        print("fixtures:", json.dumps(report["fixtures"], ensure_ascii=False))
    try:
        sys.path.insert(0, str(pathlib.Path(__file__).resolve().parent))
        import complete_satellites
        complete_satellites.main(["--from-dir", args.from_dir] if args.from_dir else [])
    except Exception as error:  # noqa: BLE001
        print("complete_satellites:", error)
    return 0


if __name__ == "__main__":
    sys.exit(main())
