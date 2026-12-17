import pathlib

p = pathlib.Path('scripts/collect_livefeed.py')
s = p.read_text(encoding='utf-8')

helper = '''

def parse_full_channels(raw):
    if not raw:
        return []
    text = html_lib.unescape(raw).strip()
    if not text:
        return []
    try:
        data = json.loads(text)
    except Exception:
        data = None
    if isinstance(data, dict):
        data = data.get("channels") or data.get("items") or None
    out = []
    if isinstance(data, list):
        for entry in data:
            if isinstance(entry, str):
                name = clean_name(entry)
                if name:
                    out.append({"name": name, "online": False, "satellites": [], "commentator": None})
                continue
            if not isinstance(entry, dict):
                continue
            name = clean_name(text_of(entry.get("name") or entry.get("channel") or entry.get("channel_name") or ""))
            if not name:
                continue
            sats = []
            raw_sats = entry.get("satellites") or []
            if isinstance(raw_sats, list):
                for sat in raw_sats:
                    if isinstance(sat, dict):
                        sname = clean_name(sat.get("sat") or sat.get("satellite") or sat.get("name"))
                        tp = clean_name(sat.get("tp") or sat.get("transponder") or sat.get("frequency_text"))
                        if not tp and sat.get("frequency"):
                            tp = " ".join(str(x) for x in [sat.get("frequency"), sat.get("polarity"), sat.get("symbol_rate")] if x)
                        sats.append({"sat": sname, "tp": tp})
                    elif isinstance(sat, str):
                        sats.append({"sat": clean_name(sat), "tp": None})
            if not sats:
                sat = clean_name(entry.get("sat") or entry.get("satellite"))
                tp = clean_name(entry.get("tp") or entry.get("transponder"))
                if sat or tp:
                    sats.append({"sat": sat, "tp": tp})
            out.append({"name": name, "online": bool(entry.get("online")) or bool(entry.get("is_online")) or is_platform({"name": name, "online": bool(entry.get("online"))}), "satellites": [x for x in sats if x.get("sat") or x.get("tp")], "commentator": clean_name(entry.get("commentator") or entry.get("commentator_ar"))})
        return out
    if chr(10) in text:
        for line in text.splitlines():
            name = clean_name(line)
            if name:
                out.append({"name": name, "online": False, "satellites": [], "commentator": None})
    return out
'''

assert '\n\ndef is_platform(channel: dict) -> bool:' in s
s = s.replace('\n\ndef is_platform(channel: dict) -> bool:', helper + '\n\ndef is_platform(channel: dict) -> bool:', 1)

old = '        rows.append(\n            {\n                "home": text_of(teams[0][0]),'
new = '        full = parse_full_channels(attrs.get("full-channels"))\n        if len(full) > len(channels):\n            channels = full\n        rows.append(\n            {\n                "home": text_of(teams[0][0]),'
assert old in s
s = s.replace(old, new, 1)

old = '''    return {
        "channel_en": channel_name,
        "channel_ar": channel_ar,
        "platform": platform_name,
        "platform_ar": platform_ar,
        "commentator": names[0] if names else None,
        "commentators": names,
        "satellites": satellites,
    }'''
new = '''    full_channels = []
    for item in channels:
        name = item.get("name")
        if not name:
            continue
        bare = bare_name(name)
        online = bool(item.get("online")) or is_platform(item)
        full_channels.append({
            "name": bare or name,
            "name_raw": name,
            "name_ar": channel_ar_for(bare) or (platform_ar_for(name) if online else None),
            "name_en": bare,
            "online": online,
            "commentator": item.get("commentator"),
            "satellites": item.get("satellites") or [],
        })
    return {
        "channel_en": channel_name,
        "channel_ar": channel_ar,
        "platform": platform_name,
        "platform_ar": platform_ar,
        "commentator": names[0] if names else None,
        "commentators": names,
        "satellites": satellites,
        "livefeed_channels": full_channels,
    }'''
assert old in s
s = s.replace(old, new, 1)

old = '''    if fields.get("satellites") and not entry.get("satellites"):
        entry["satellites"] = fields["satellites"]
        written.append("satellites")
    if written:'''
new = '''    if fields.get("satellites") and not entry.get("satellites"):
        entry["satellites"] = fields["satellites"]
        written.append("satellites")
    live_channels = fields.get("livefeed_channels")
    if isinstance(live_channels, list) and live_channels:
        entry["livefeed_channels"] = live_channels
        entry["livefeed_channels_count"] = len(live_channels)
        written.append("livefeed_channels")
    if written:'''
assert old in s
s = s.replace(old, new, 1)

old = '''                "commentator": saved.get("commentator"),
                "satellites": saved.get("satellites"),
            },'''
new = '''                "commentator": saved.get("commentator"),
                "satellites": saved.get("satellites"),
                "livefeed_channels": saved.get("livefeed_channels"),
            },'''
assert old in s
s = s.replace(old, new, 1)

old = '''            "commentator": fields.get("commentator"),
            "satellites": fields.get("satellites"),
            "league": row.get("league"),'''
new = '''            "commentator": fields.get("commentator"),
            "satellites": fields.get("satellites"),
            "livefeed_channels": fields.get("livefeed_channels"),
            "league": row.get("league"),'''
assert old in s
s = s.replace(old, new, 1)

old = '''                "commentator": fields.get("commentator"),
                "satellites": fields.get("satellites"),
                "written": written,'''
new = '''                "commentator": fields.get("commentator"),
                "satellites": fields.get("satellites"),
                "channels_count": len(fields.get("livefeed_channels") or []),
                "written": written,'''
assert old in s
s = s.replace(old, new, 1)
p.write_text(s, encoding='utf-8')

p = pathlib.Path('scripts/build_channels_catalog.py')
s = p.read_text(encoding='utf-8')

anchor = 'def parse_position(value: object) -> str | None:'
helper = '''TP_RE = re.compile(r"(\\d{4,5}(?:\\.\\d+)?)\\s*([HVLhvlRr]?)\\s*(\\d{4,5})?")
FEC_RE = re.compile(r"\\b(\\d/\\d)\\b")
MOD_RE = re.compile(r"(?i)\\b(DVB-S2X|DVB-S2|DVB-S|8PSK|QPSK|16APSK|32APSK|HEVC|H\\.?265)\\b")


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


'''
assert anchor in s
s = s.replace(anchor, helper + anchor, 1)

old = '''            channels_out.sort(
                key=lambda c: (
                    (c["name_ar"] or c["name"]) != own if own else True,
                    not c["satellites"],
                    c["name_ar"] or c["name"],
                )
            )

            entry["channels"] = channels_out'''
new = '''            channels_out.sort(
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

            entry["channels"] = channels_out'''
assert old in s
s = s.replace(old, new, 1)
p.write_text(s, encoding='utf-8')
print('patched ok')
