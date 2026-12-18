#!/usr/bin/env python3
"""tg_userbot_goals.py — سحب أهداف تيليجرام بحساب صاحب المشروع (Telethon userbot).

ليه: collect_telegram.py بيقرا النسخة العامة t.me/s، ودي مش بتشوف:
  - القنوات والمجموعات الخاصة اللي الحساب عضو فيها
  - الفيديوهات اللي تيليجرام مخبيها في الويب («Media is too big»)
فالطريق ده بيدخل بحساب صاحب المشروع نفسه (بعد كود تحقق) ويجيب الاتنين.

الأوامر:
  python scripts/tg_userbot_goals.py send_code            # يبعت كود التحقق (أو يقول session_ok لو الجلسة موجودة)
  python scripts/tg_userbot_goals.py login --code 12345   # يكمّل الدخول ويحفظ الجلسة مشفّرة
  python scripts/tg_userbot_goals.py scrape               # يسحب الأهداف من كل الشاتات
  python scripts/tg_userbot_goals.py scrape --folder Gool # يسحب شاتات فولدر «Gool» بس (المصدر الرئيسي)

السرية: الريبو عام. جلسة تيليجرام و phone_code_hash بيتخزنوا مشفّرين في ملف
حالة (TG_AUTH_FILE، الافتراضي .tg-auth/state.enc) بمفتاح مشتق من TG_API_HASH،
والملف بيتحفظ في GitHub Actions cache مش في الريبو. ولا الجلسة ولا أي مفتاح
بيتطبعوا في اللوج أو بيتكوميتوا.

متغيرات البيئة: TG_API_ID · TG_API_HASH · TG_PHONE · TG_CODE · TG_PASSWORD (لو
الحساب عليه كلمة سر خطوتين) · TG_AUTH_FILE · TG_USERBOT_MSG_LIMIT ·
TG_USERBOT_MAX_DOWNLOADS · TG_USERBOT_MAX_MB · TG_USERBOT_FOLDER · TG_USERBOT_FOLDER_ID.
"""

from __future__ import annotations

import argparse
import asyncio
import base64
import datetime as dt
import hashlib
import hmac
import json
import os
import pathlib
import sys

HERE = pathlib.Path(__file__).resolve().parent
ROOT = HERE.parent
sys.path.insert(0, str(HERE))

from collect_telegram import (  # noqa: E402
    CAIRO,
    DATA_DIR,
    GOAL_DIR,
    GOAL_WINDOW_HOURS,
    MAX_CLIPS_JSON_BYTES,
    MAX_GOAL_IMAGE_BYTES,
    SEED_CHANNELS,
    SOURCES_PATH,
    Fixtures,
    classify,
    clean_excerpt,
    clip_key,
    competition_in,
    iso,
    load_json,
    match_key,
    parse_goal,
    parse_iso,
    quality,
    save_json,
)

AUTH_FILE = pathlib.Path(os.environ.get("TG_AUTH_FILE") or (ROOT / ".tg-auth" / "state.enc"))
CUTOFF_HOURS = int(os.environ.get("TG_USERBOT_CUTOFF_HOURS") or "168")
KEEP_HOURS = int(os.environ.get("TG_USERBOT_KEEP_HOURS") or str(CUTOFF_HOURS))
MSG_LIMIT = int(os.environ.get("TG_USERBOT_MSG_LIMIT") or "500")
MAX_DOWNLOADS = int(os.environ.get("TG_USERBOT_MAX_DOWNLOADS") or "20")
MAX_CLIPS_BYTES = int(os.environ.get("TG_USERBOT_MAX_CLIPS_BYTES") or "3000000")
MAX_VIDEO_MB = int(os.environ.get("TG_USERBOT_MAX_MB") or "12")
MAX_VIDEO_BYTES_USERBOT = MAX_VIDEO_MB * 1024 * 1024


# ------------------------------------------------------------------ الحالة المشفّرة


def gh_output(**values: str) -> None:
    path = os.environ.get("GITHUB_OUTPUT")
    if not path:
        return
    try:
        with open(path, "a", encoding="utf-8") as handle:
            for key, value in values.items():
                handle.write(f"{key}={value}\n")
    except OSError:
        pass


def _state_key() -> bytes:
    api_hash = os.environ.get("TG_API_HASH") or ""
    if not api_hash:
        raise SystemExit("TG_API_HASH مش موجود في البيئة")
    return hashlib.sha256(("tg-userbot-state|" + api_hash).encode("utf-8")).digest()


def _xor_stream(key: bytes, nonce: bytes, data: bytes) -> bytes:
    stream = bytearray()
    counter = 0
    while len(stream) < len(data):
        stream.extend(hmac.new(key, nonce + counter.to_bytes(8, "big"), hashlib.sha256).digest())
        counter += 1
    return bytes(a ^ b for a, b in zip(data, bytes(stream[: len(data)])))


def save_state(state: dict) -> None:
    """تشفير الحالة (الجلسة/الهاش) بمفتاح مشتق من TG_API_HASH — الريبو عام."""
    key = _state_key()
    nonce = os.urandom(16)
    raw = json.dumps(state, ensure_ascii=False).encode("utf-8")
    cipher = _xor_stream(key, nonce, raw)
    mac = hmac.new(key, nonce + cipher, hashlib.sha256).digest()
    AUTH_FILE.parent.mkdir(parents=True, exist_ok=True)
    AUTH_FILE.write_text(base64.b64encode(nonce + mac + cipher).decode("ascii"), encoding="ascii")
    try:
        os.chmod(AUTH_FILE, 0o600)
    except OSError:
        pass


def load_state() -> dict:
    if not AUTH_FILE.exists():
        return {}
    try:
        blob = base64.b64decode(AUTH_FILE.read_text(encoding="ascii").strip())
        nonce, mac, cipher = blob[:16], blob[16:48], blob[48:]
        key = _state_key()
        if not hmac.compare_digest(mac, hmac.new(key, nonce + cipher, hashlib.sha256).digest()):
            return {}
        return json.loads(_xor_stream(key, nonce, cipher).decode("utf-8"))
    except Exception:  # noqa: BLE001 — حالة تالفة/مفتاح اتغير = نبدأ من الأول
        return {}


def _api() -> tuple[int, str, str]:
    api_id = os.environ.get("TG_API_ID") or ""
    api_hash = os.environ.get("TG_API_HASH") or ""
    phone = os.environ.get("TG_PHONE") or ""
    if not api_id or not api_hash:
        raise SystemExit("TG_API_ID / TG_API_HASH مش موجودين في البيئة")
    if not phone:
        raise SystemExit("TG_PHONE مش موجود في البيئة")
    return int(api_id), api_hash, phone


# ------------------------------------------------------------------ send_code / login


async def cmd_send_code() -> int:
    from telethon import TelegramClient
    from telethon.errors import ApiIdInvalidError, FloodWaitError
    from telethon.sessions import StringSession

    api_id, api_hash, phone = _api()
    state = load_state()
    if state.get("session"):
        client = TelegramClient(
            StringSession(state["session"]), api_id, api_hash, connection_retries=3, timeout=30
        )
        try:
            await client.connect()
            if await client.is_user_authorized():
                print("session_ok")
                gh_output(status="session_ok")
                return 0
        except Exception:  # noqa: BLE001 — جلسة قديمة فاسدة: نكمل لبعت كود جديد
            pass
        finally:
            try:
                await client.disconnect()
            except Exception:  # noqa: BLE001
                pass

    client = TelegramClient(StringSession(), api_id, api_hash, connection_retries=3, timeout=30)
    await client.connect()
    try:
        sent = await client.send_code_request(phone)
        phone_code_hash = sent.phone_code_hash
        pending_session = client.session.save()
    except FloodWaitError as error:
        print(f"flood_wait: {error.seconds}s")
        gh_output(status=f"flood_wait:{error.seconds}")
        return 5
    except ApiIdInvalidError:
        print("api_id_invalid")
        gh_output(status="api_id_invalid")
        return 6
    except Exception as error:  # noqa: BLE001
        print(f"send_code_failed: {type(error).__name__}")
        return 7
    finally:
        await client.disconnect()

    save_state({"phone": phone, "phone_code_hash": phone_code_hash, "pending_session": pending_session})
    print("code_sent")
    gh_output(status="code_sent")
    return 0


async def cmd_login(code: str) -> int:
    from telethon import TelegramClient
    from telethon.errors import (
        ApiIdInvalidError,
        FloodWaitError,
        PhoneCodeExpiredError,
        PhoneCodeInvalidError,
        SessionPasswordNeededError,
    )
    from telethon.sessions import StringSession

    api_id, api_hash, phone = _api()
    state = load_state()
    phone_code_hash = state.get("phone_code_hash")
    if not code:
        print("no_code: ابعث الكود في input code")
        return 2
    if not phone_code_hash:
        print("no_pending_code: شغّل send_code الأول")
        return 2

    pending_session = state.get("pending_session") or ""
    client = TelegramClient(StringSession(pending_session), api_id, api_hash, connection_retries=3, timeout=30)
    await client.connect()
    try:
        try:
            await client.sign_in(phone=phone, code=code, phone_code_hash=phone_code_hash)
        except SessionPasswordNeededError:
            password = os.environ.get("TG_PASSWORD") or ""
            if not password:
                try:  # نكمّل من نفس الجلسة لو كلمة السر اتكتبت بعدين
                    save_state({"phone": phone, "pending_session": client.session.save()})
                except Exception:  # noqa: BLE001
                    pass
                print("needs_2fa: الحساب عليه كلمة سر خطوتين — محتاج TG_PASSWORD")
                return 4
            await client.sign_in(password=password)
        except (PhoneCodeInvalidError, PhoneCodeExpiredError) as error:
            print(f"code_rejected: {type(error).__name__}")
            return 3
        except FloodWaitError as error:
            print(f"flood_wait: {error.seconds}s")
            return 5
        except ApiIdInvalidError:
            print("api_id_invalid")
            return 6
        if not await client.is_user_authorized():
            print("login_failed")
            return 3
        session_str = client.session.save()
    finally:
        await client.disconnect()

    save_state({"phone": phone, "session": session_str})
    print("login_ok")
    gh_output(status="login_ok")
    return 0


# ------------------------------------------------------------------ سحب الأهداف


def _channel_label(entity) -> str:
    username = getattr(entity, "username", None)
    if username:
        return username
    title = getattr(entity, "title", None)
    return title or f"private_{abs(int(entity.id))}"


def _post_url(entity, msg_id: int) -> str:
    username = getattr(entity, "username", None)
    if username:
        return f"https://t.me/{username}/{msg_id}"
    raw_id = abs(int(entity.id))
    cid = raw_id - 1000000000000 if raw_id > 1000000000000 else raw_id
    return f"https://t.me/c/{cid}/{msg_id}"


def _video_media(msg):
    """يرجّع ميديا الفيديو لو الرسالة فيها فيديو (مش GIF/صورة)."""
    doc = getattr(msg, "document", None)
    mime = (getattr(doc, "mime_type", "") or "") if doc is not None else ""
    if getattr(msg, "video", None) or getattr(msg, "animation", None) or mime.startswith("video"):
        return getattr(msg, "media", None) or doc
    return None


async def download_capped(client, media, dest: pathlib.Path, max_bytes: int):
    """تنزيل ملف بحد أقصى للحجم (بث مباشر من تيليجرام)."""
    dest.parent.mkdir(parents=True, exist_ok=True)
    part = dest.with_suffix(dest.suffix + ".part")
    part.unlink(missing_ok=True)
    written = 0
    try:
        async for chunk in client.iter_download(media, request_size=524288):
            if not chunk:
                continue
            written += len(chunk)
            if written > max_bytes:
                part.unlink(missing_ok=True)
                return False, written, "too_big"
            with part.open("ab") as handle:
                handle.write(chunk)
    except Exception as error:  # noqa: BLE001
        part.unlink(missing_ok=True)
        return False, 0, type(error).__name__
    if written < 2048:
        part.unlink(missing_ok=True)
        return False, written, "empty"
    part.replace(dest)
    return True, written, None


async def download_thumb(client, msg, dest: pathlib.Path) -> bool:
    dest.parent.mkdir(parents=True, exist_ok=True)
    for thumb in (-1, 0):
        try:
            result = await client.download_media(msg, file=str(dest), thumb=thumb)
        except Exception:  # noqa: BLE001 — مفيش صورة غلاف أو الصيغة مش مدعومة
            continue
        if result and dest.exists() and dest.stat().st_size > 1024:
            return True
    dest.unlink(missing_ok=True)
    return False


MERGE_SKIP = {
    "channels", "sources", "sources_count", "merge_base", "id", "media_local",
    "media_url", "media_status", "media_size", "alt_posts", "sources", "fingerprint",
    "telegram_link",
}


def merge_clip(clips: dict, loose_index: dict, candidate: dict, handle: str, post_url: str) -> bool:
    """دمج هدف userbot في نفس منطق collect_telegram (توحيد على الفريقين + الدقيقة)."""
    base = candidate["merge_base"]
    key = loose_index.get(base, candidate["id"])
    candidate["id"] = key
    existing = clips.get(key)
    if existing is None:
        clips[key] = candidate
        loose_index.setdefault(base, key)
        return True

    channels = list(existing.get("channels") or [existing.get("channel")])
    if handle and handle not in channels:
        channels.append(handle)
    existing["channels"] = channels
    existing["via_userbot"] = True

    sources = list(existing.get("sources") or existing.get("alt_posts") or [existing.get("post_url")])
    if post_url and post_url not in sources:
        sources.append(post_url)
    existing["sources"] = sources[:12]
    existing["sources_count"] = len(existing["sources"])
    alts = list(existing.get("alt_posts") or [existing.get("post_url")])
    if post_url and post_url not in alts:
        alts.append(post_url)
    existing["alt_posts"] = alts[:12]

    for field in ("assist_ar", "player_ar", "score_home", "score_away", "goal_no", "published_at"):
        if existing.get(field) in (None, "") and candidate.get(field) not in (None, ""):
            existing[field] = candidate[field]
    if not existing.get("media_cdn") and candidate.get("media_cdn"):
        existing["media_cdn"] = candidate["media_cdn"]
    if quality(candidate) > quality(existing):
        for field, value in candidate.items():
            if field in MERGE_SKIP:
                continue
            if value not in (None, ""):
                existing[field] = value
        existing["channels"] = channels
        existing["sources"] = sources[:12]
        existing["sources_count"] = len(existing["sources"])
    return False


def _folder_title(folder) -> str:
    title = getattr(folder, "title", "") or ""
    if hasattr(title, "text"):
        title = title.text or ""
    return str(title).strip()


def _folder_peer_ids(folder, attr: str) -> list[int]:
    ids: list[int] = []
    for peer in getattr(folder, attr, None) or []:
        pid = None
        for name in ("channel_id", "chat_id", "user_id"):
            pid = getattr(peer, name, None)
            if pid:
                break
        if pid:
            ids.append(int(pid))
    return ids


async def _resolve_folder(client, name: str, folder_id: int | None, errors: list[dict]):
    """يدور على فولدر تيليجرام بالاسم (Gool) وبعدها بالـfolder id كـfallback."""
    from telethon.tl.functions.messages import GetDialogFiltersRequest

    filters = []
    try:
        result = await client(GetDialogFiltersRequest())
        raw_filters = getattr(result, "filters", None)
        if raw_filters is None:
            raw_filters = result if isinstance(result, list) else []
        filters = list(raw_filters or [])
    except Exception as error:  # noqa: BLE001
        errors.append({"channel": "folder_filters", "error": type(error).__name__})
        print(f"dialog_filters_failed: {type(error).__name__}")

    wanted = (name or "").strip().lower()
    chosen = None
    if wanted:
        for folder in filters:
            if _folder_title(folder).lower() == wanted:
                chosen = folder
                break
        if chosen is None:
            for folder in filters:
                if wanted in _folder_title(folder).lower():
                    chosen = folder
                    break
        if chosen is None and wanted.isdigit():
            for folder in filters:
                if int(getattr(folder, "id", -1)) == int(wanted):
                    chosen = folder
                    break
    if chosen is None and folder_id is not None:
        for folder in filters:
            if int(getattr(folder, "id", -1)) == int(folder_id):
                chosen = folder
                break
    titles = [f"{_folder_title(f)}({getattr(f, 'id', '?')})" for f in filters]
    return chosen, titles


async def _folder_entities(client, folder, errors: list[dict]):
    """قنوات/جروبات الفولدر — من include_peers/pinned_peers وبعدها fallback بالـdialogs."""
    fid = int(getattr(folder, "id", 0) or 0)
    excluded = set(_folder_peer_ids(folder, "exclude_peers"))
    entities: list[object] = []
    seen: set[int] = set()

    for attr in ("include_peers", "pinned_peers"):
        for peer in getattr(folder, attr, None) or []:
            if getattr(peer, "user_id", None):
                continue  # الفولدر ده قنوات أهداف — الحسابات الشخصية مش هدف
            try:
                entity = await client.get_entity(peer)
            except Exception as error:  # noqa: BLE001
                errors.append({"channel": "folder_peer", "error": type(error).__name__})
                continue
            pid = int(getattr(entity, "id", 0) or 0)
            if not pid or pid in seen or pid in excluded:
                continue
            if not (getattr(entity, "title", None) or getattr(entity, "username", None)):
                continue
            seen.add(pid)
            entities.append(entity)

    # fallback: أي dialog واخد نفس folder id (لو نسخة تيليجرام ما رجّعتش peers)
    try:
        async for dialog in client.iter_dialogs():
            entity = dialog.entity
            pid = int(getattr(entity, "id", 0) or 0)
            if not pid or pid in seen or pid in excluded:
                continue
            if not (getattr(dialog, "is_channel", False) or getattr(dialog, "is_group", False)):
                continue
            d_folder = getattr(dialog, "folder_id", None)
            if d_folder is None:
                d_folder = getattr(dialog, "folder", None)
            if d_folder is None:
                continue
            if hasattr(d_folder, "id"):
                d_folder = d_folder.id
            try:
                if int(d_folder) != fid:
                    continue
            except (TypeError, ValueError):
                continue
            seen.add(pid)
            entities.append(entity)
    except Exception as error:  # noqa: BLE001
        errors.append({"channel": "dialogs", "error": type(error).__name__})
    return entities


async def cmd_scrape(folder_name: str = "", folder_id: int | None = None) -> int:
    from telethon import TelegramClient
    from telethon.sessions import StringSession

    api_id, api_hash, _phone = _api()
    state = load_state()
    session_str = state.get("session")
    if not session_str:
        print("no_session: شغّل send_code وبعدها login --code")
        return 3

    client = TelegramClient(
        StringSession(session_str), api_id, api_hash,
        connection_retries=5, timeout=30, flood_sleep_threshold=180,
    )
    await client.connect()
    try:
        if not await client.is_user_authorized():
            print("session_invalid: الجلسة انتهت — محتاج login جديد")
            return 3
        try:
            state["session"] = client.session.save()
            save_state(state)
        except Exception:  # noqa: BLE001
            pass

        now = dt.datetime.now(CAIRO)
        cutoff = now - dt.timedelta(hours=CUTOFF_HOURS)

        targets: list[tuple[object, str, bool]] = []
        seen_ids: set[int] = set()
        errors: list[dict] = []
        folder_mode = bool((folder_name or "").strip()) or folder_id is not None
        folder_info = None

        if folder_mode:
            # وضع الفولدر: شاتات فولدر «Gool» هي قايمة المصادر الرئيسية بدل كل الـdialogs
            chosen, titles = await _resolve_folder(client, (folder_name or "").strip(), folder_id, errors)
            if chosen is None:
                print("folder_not_found: " + (", ".join(titles[:20]) or "مفيش فولدرز"))
                print(f"folder_wanted: name={folder_name!r} id={folder_id!r}")
                return 4
            folder_entities = await _folder_entities(client, chosen, errors)
            folder_info = {
                "name": _folder_title(chosen),
                "id": int(getattr(chosen, "id", 0) or 0),
                "channels": [],
            }
            for entity in folder_entities:
                pid = int(entity.id)
                if pid in seen_ids:
                    continue
                seen_ids.add(pid)
                handle = _channel_label(entity)
                is_private = not bool(getattr(entity, "username", None))
                targets.append((entity, handle, is_private))
                folder_info["channels"].append(
                    {
                        "label": handle,
                        "username": getattr(entity, "username", None),
                        "id": pid,
                        "is_private": is_private,
                    }
                )
            print(
                f"folder_ok: {folder_info['name']} (id={folder_info['id']}) | "
                f"{len(targets)} شات في الفولدر"
            )
            sources = load_json(SOURCES_PATH, {})
            handles: list[str] = []
            if isinstance(sources, dict):
                for item in sources.get("channels") or []:
                    if isinstance(item, dict) and item.get("handle") and item.get("kind") != "private":
                        handles.append(item["handle"])
            if not handles:
                handles = [seed["handle"] for seed in SEED_CHANNELS]
            added_sources = 0
            for handle in handles:
                try:
                    entity = await client.get_entity(handle)
                except Exception as error:  # noqa: BLE001
                    errors.append({"channel": handle, "error": type(error).__name__})
                    continue
                pid = int(entity.id)
                if pid in seen_ids:
                    continue
                seen_ids.add(pid)
                targets.append((entity, handle, False))
                added_sources += 1
            try:
                async for dialog in client.iter_dialogs():
                    entity = dialog.entity
                    if not (dialog.is_channel or dialog.is_group):
                        continue
                    pid = int(entity.id)
                    if pid in seen_ids:
                        continue
                    seen_ids.add(pid)
                    targets.append(
                        (entity, _channel_label(entity), not bool(getattr(entity, "username", None)))
                    )
            except Exception as error:  # noqa: BLE001
                errors.append({"channel": "dialogs", "error": type(error).__name__})
            print(f"wide_ok: +{added_sources} مصدر | إجمالي {len(targets)} شات")
        else:
            # 1) القنوات العامة من فهرس collect_telegram
            sources = load_json(SOURCES_PATH, {})
            handles: list[str] = []
            if isinstance(sources, dict):
                for item in sources.get("channels") or []:
                    if isinstance(item, dict) and item.get("handle") and item.get("kind") != "private":
                        handles.append(item["handle"])
            if not handles:
                handles = [seed["handle"] for seed in SEED_CHANNELS]

            for handle in handles:
                try:
                    entity = await client.get_entity(handle)
                except Exception as error:  # noqa: BLE001
                    errors.append({"channel": handle, "error": type(error).__name__})
                    continue
                pid = int(entity.id)
                if pid in seen_ids:
                    continue
                seen_ids.add(pid)
                targets.append((entity, handle, False))

            # 2) كل قنوات ومجموعات الحساب (منها اللي مش ليها username = خاصة)
            try:
                async for dialog in client.iter_dialogs():
                    entity = dialog.entity
                    if not (dialog.is_channel or dialog.is_group):
                        continue
                    pid = int(entity.id)
                    if pid in seen_ids:
                        continue
                    seen_ids.add(pid)
                    targets.append(
                        (entity, _channel_label(entity), not bool(getattr(entity, "username", None)))
                    )
            except Exception as error:  # noqa: BLE001
                errors.append({"channel": "dialogs", "error": type(error).__name__})

        fixtures_payload = load_json(DATA_DIR / "fixtures.json", {})
        fixtures_matches = fixtures_payload.get("matches") if isinstance(fixtures_payload, dict) else None
        fixtures_index = Fixtures([m for m in (fixtures_matches or []) if isinstance(m, dict)])

        clips_prev = load_json(DATA_DIR / "goal_clips.json", {})
        clips: dict[str, dict] = {}
        loose_index: dict[str, str] = {}
        for clip in (clips_prev.get("items") or []) if isinstance(clips_prev, dict) else []:
            if isinstance(clip, dict) and clip.get("id"):
                clips[clip["id"]] = clip
                base = clip.get("merge_base")
                if base:
                    loose_index.setdefault(base, clip["id"])

        userbot_posts: list[dict] = []
        clip_msgs: dict[str, tuple] = {}
        seen_urls: set[str] = set()
        scanned = len(targets)
        posts_read = 0
        goal_posts = 0
        new_clips = 0
        merged = 0

        for entity, label, is_private in targets:
            try:
                async for msg in client.iter_messages(entity, limit=MSG_LIMIT):
                    published = msg.date.astimezone(CAIRO) if msg.date else None
                    if published and published < cutoff:
                        break
                    posts_read += 1
                    text = msg.message or ""
                    if not text or classify(text) != "goal":
                        continue
                    goal = parse_goal(text)
                    if not goal:
                        continue
                    url = _post_url(entity, msg.id)
                    if url in seen_urls:
                        continue
                    seen_urls.add(url)
                    goal_posts += 1
                    date = published.date().isoformat() if published else None
                    fixture = fixtures_index.link(goal["scoring_team"], goal["opponent"], date)
                    if fixture and fixture.get("game_id"):
                        target_id = fixture["game_id"]
                        home_ar = fixture.get("home_ar") or goal["scoring_team"]
                        away_ar = fixture.get("away_ar") or goal["opponent"]
                        in_fixtures = True
                    else:
                        target_id = match_key(goal["scoring_team"], goal["opponent"], date)
                        home_ar, away_ar = goal["scoring_team"], goal["opponent"]
                        in_fixtures = False
                    key, base = clip_key(home_ar, away_ar, goal["minute_label"], goal.get("player_ar"))
                    media = _video_media(msg)
                    candidate = {
                        "id": key,
                        "merge_base": base,
                        "match_id": target_id,
                        "match_in_fixtures": in_fixtures,
                        "team": goal["scoring_team"],
                        "opponent": goal["opponent"],
                        "home_ar": home_ar,
                        "away_ar": away_ar,
                        "score_home": goal.get("score_home"),
                        "score_away": goal.get("score_away"),
                        "goal_no": goal.get("goal_no"),
                        "player_ar": goal.get("player_ar"),
                        "assist_ar": goal.get("assist_ar"),
                        "minute": goal["minute"],
                        "minute_label": goal["minute_label"],
                        "penalty": goal.get("penalty", False),
                        "own_goal": goal.get("own_goal", False),
                        "post_url": url,
                        "telegram_link": url,
                        "fingerprint": key,
                        "channel": label,
                        "channels": [label],
                        "sources": [url],
                        "sources_count": 1,
                        "alt_posts": [url],
                        "published_at": iso(published) if published else None,
                        "date": date,
                        "media_url": None,
                        "media_local": None,
                        "media_cdn": None,
                        "media_size": None,
                        "media_status": "pending" if media is not None else "no_video",
                        "media_kind": "video" if media is not None else "none",
                        "thumb": None,
                        "thumb_local": None,
                        "raw_text": clean_excerpt(text, 400),
                        "via_userbot": True,
                    }
                    if merge_clip(clips, loose_index, candidate, label, url):
                        new_clips += 1
                    else:
                        merged += 1
                    clip_msgs[candidate["id"]] = (msg, entity, label)
                    userbot_posts.append(
                        {
                            "post_url": url,
                            "channel": label,
                            "is_private": is_private,
                            "published_at": iso(published) if published else None,
                            "raw_text": clean_excerpt(text, 400),
                            "has_video": media is not None,
                            "via": "userbot",
                            **goal,
                        }
                    )
            except Exception as error:  # noqa: BLE001 — قناة واحدة تفشل ما توقفش الباقي
                errors.append({"channel": label, "error": type(error).__name__})
            await asyncio.sleep(0.5)

        # ---- تنزيل الفيديوهات والصور (حساب واحد: الفيديو الكامل اللي الويب مش شايفه)
        ordered = sorted(clips.values(), key=lambda c: c.get("published_at") or "", reverse=True)
        window_start = now - dt.timedelta(hours=KEEP_HOURS)
        downloaded_videos = 0
        downloaded_thumbs = 0
        skipped_big = 0
        downloads = 0

        for clip in ordered:
            stamp = parse_iso(clip.get("published_at")) or parse_iso(clip.get("date"))
            if stamp and stamp < window_start:
                continue
            if downloads >= MAX_DOWNLOADS:
                break
            source = clip_msgs.get(clip.get("id"))
            if not source:
                continue
            msg, _entity, _label = source
            key_id = clip.get("match_id") or clip.get("date") or "unknown"
            media = _video_media(msg)
            if media is not None and not clip.get("media_local"):
                dest = GOAL_DIR / str(key_id) / f"{msg.id}.mp4"
                if dest.exists() and dest.stat().st_size > 2048:
                    ok, size, reason = True, dest.stat().st_size, None
                else:
                    ok, size, reason = await download_capped(client, media, dest, MAX_VIDEO_BYTES_USERBOT)
                    downloads += 1
                if ok:
                    clip["media_local"] = str(dest.relative_to(ROOT))
                    clip["media_url"] = clip["media_local"]
                    clip["media_status"] = "local"
                    clip["media_size"] = size
                    clip["media_kind"] = "video"
                    clip["media_source"] = "userbot"
                    downloaded_videos += 1
                elif reason == "too_big":
                    skipped_big += 1
                    clip["media_size"] = size
                    if clip.get("media_status") in (None, "", "pending", "no_video", "thumb_only"):
                        clip["media_status"] = "userbot_too_big"
            if not clip.get("thumb_local") and downloads < MAX_DOWNLOADS:
                thumb_dest = GOAL_DIR / str(key_id) / f"{msg.id}.jpg"
                if thumb_dest.exists() and thumb_dest.stat().st_size > 1024:
                    ok_thumb = True
                else:
                    ok_thumb = await download_thumb(client, msg, thumb_dest)
                    if ok_thumb:
                        downloads += 1
                if ok_thumb:
                    clip["thumb_local"] = str(thumb_dest.relative_to(ROOT))
                    downloaded_thumbs += 1

        for clip in ordered:
            if clip.get("media_local") and not clip.get("media_url"):
                clip["media_url"] = clip["media_local"]
                clip["media_status"] = "local"
            if not clip.get("telegram_link"):
                clip["telegram_link"] = clip.get("post_url")
            merged_sources: list[str] = []
            for link in [clip.get("post_url")] + list(clip.get("alt_posts") or []) + list(clip.get("sources") or []):
                if link and link not in merged_sources:
                    merged_sources.append(link)
            clip["sources"] = merged_sources[:12]
            clip["sources_count"] = len(clip["sources"])
            if not clip.get("fingerprint"):
                clip["fingerprint"] = clip.get("id")

        # ---- الاحتفاظ (نفس نافذة collect_telegram) والحجم
        kept: list[dict] = []
        for clip in ordered:
            stamp = parse_iso(clip.get("published_at")) or parse_iso(clip.get("date"))
            if stamp and stamp < window_start:
                continue
            kept.append(clip)

        def payload_for(items: list[dict]) -> dict:
            return {
                "updated_at": iso(now),
                "window_hours": KEEP_HOURS,
                "note": "أهداف تيليجرام موحّدة (مفتاح: الفريقين + الدقيقة + اللاعب) — الأحدث الأول",
                "count": len(items),
                "items": items,
            }

        trimmed = 0
        while (
            len(json.dumps(payload_for(kept), ensure_ascii=False).encode("utf-8")) > MAX_CLIPS_BYTES
            and len(kept) > 50
        ):
            kept = kept[:-25]
            trimmed += 25

        save_json(DATA_DIR / "goal_clips.json", payload_for(kept))

        private_targets = sum(1 for _, _, is_private in targets if is_private)
        if folder_info is not None:
            save_json(
                DATA_DIR / "telegram_goal_folder.json",
                {
                    "updated_at": iso(now),
                    "note": "شاتات فولدر الأهداف في تيليجرام — قايمة المصادر الرئيسية للسحب",
                    "folder": folder_info["name"],
                    "folder_id": folder_info["id"],
                    "channels_count": len(folder_info["channels"]),
                    "channels": folder_info["channels"],
                },
            )
        payload = {
            "updated_at": iso(now),
            "mode": "userbot",
            "scrape_mode": "folder" if folder_mode else "all",
            "folder": folder_info,
            "note": "أهداف سحبها حساب تيليجرام صاحب المشروع (Telethon) — قنوات عامة وخاصة، "
                    "بالفيديو الكامل. الدمج في goal_clips.json على مفتاح (الفريقين + الدقيقة + اللاعب).",
            "channels_scanned": scanned,
            "channels_public": scanned - private_targets,
            "channels_private": private_targets,
            "posts_read": posts_read,
            "goal_posts": goal_posts,
            "new_clips": new_clips,
            "merged_duplicates": merged,
            "videos_downloaded": downloaded_videos,
            "thumbs_downloaded": downloaded_thumbs,
            "skipped_too_big": skipped_big,
            "max_video_mb": MAX_VIDEO_MB,
            "trimmed_for_size": trimmed,
            "clips_total": len(kept),
            "cutoff_hours": CUTOFF_HOURS,
            "keep_hours": KEEP_HOURS,
            "errors": errors[:40],
            "items": userbot_posts[-4000:],
        }
        save_json(DATA_DIR / "telegram_userbot_goals.json", payload)

        print(
            f"RESULT userbot: {scanned} شات ({private_targets} خاص) | {posts_read} رسالة | "
            f"أهداف {goal_posts} | كليبات جديدة {new_clips} | اتحوّلت {merged} | "
            f"فيديو {downloaded_videos} | صور {downloaded_thumbs} | كبير {skipped_big} | "
            f"كليبات كلي {len(kept)}"
        )
        if errors:
            print(f"أخطاء في {len(errors)} شات: " + ", ".join(f"{e['channel']}({e['error']})" for e in errors[:8]))
        return 0
    finally:
        await client.disconnect()


# ------------------------------------------------------------------ main


def main(argv: list[str] | None = None) -> int:
    parser = argparse.ArgumentParser(description="تيليجرام userbot لسحب الأهداف (Telethon)")
    sub = parser.add_subparsers(dest="command", required=True)
    sub.add_parser("send_code", help="يبعت كود التحقق (أو يقول session_ok لو الجلسة موجودة)")
    login_parser = sub.add_parser("login", help="يكمّل الدخول بكود التحقق ويحفظ الجلسة مشفّرة")
    login_parser.add_argument("--code", default="", help="كود التحقق")
    scrape_parser = sub.add_parser("scrape", help="يسحب الأهداف من القنوات العامة والخاصة ويدمجها")
    scrape_parser.add_argument(
        "--folder",
        default=os.environ.get("TG_USERBOT_FOLDER") or "",
        help="اسم فولدر تيليجرام (مثلاً Gool) — يسحب شاتاته بس بدل كل الـdialogs",
    )
    scrape_parser.add_argument(
        "--folder-id",
        default=os.environ.get("TG_USERBOT_FOLDER_ID") or "",
        help="folder id احتياطي لو اسم الفولدر مش مطابق",
    )
    args = parser.parse_args(argv)

    if args.command == "send_code":
        return asyncio.run(cmd_send_code())
    if args.command == "login":
        code = (args.code or os.environ.get("TG_CODE") or "").strip().replace(" ", "")
        return asyncio.run(cmd_login(code))
    if args.command == "scrape":
        folder_id = None
        raw_fid = str(getattr(args, "folder_id", "") or "").strip()
        if raw_fid:
            try:
                folder_id = int(raw_fid)
            except ValueError:
                print(f"folder_id_invalid: {raw_fid}")
                return 2
        return asyncio.run(cmd_scrape(getattr(args, "folder", "") or "", folder_id))
    parser.print_help()
    return 1


if __name__ == "__main__":
    sys.exit(main())
