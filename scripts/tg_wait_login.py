#!/usr/bin/env python3
"""tg_wait_login.py — يبعت كود تيليجرام ويسجّل الدخول في نفس الجلسة ونفس الـrun.

المشكلة القديمة: send_code كان في run والـlogin في run تاني، فتيليجرام يرفض الكود
لأنه اتكتب من جلسة/جهاز مختلف عن اللي طلب الكود. هنا نفس الـTelegramClient بيفضل
مفتوح: يبعت الكود، يستنى الكود من ملف tg_code.txt (فرع tg-code) كل TG_CODE_POLL
ثانية لمدة TG_CODE_WAIT، وأول ما الكود يوصل يسجّل الدخول ويحفظ الجلسة مشفّرة.

- الكود القديم اللي موجود في الملف قبل إرسال الكود الجديد بيتجاهل، والملف بيتفضّى
  أول ما الكود يتقري عشان ما يتقراش تاني بالغلط.
- القراءة من GitHub Contents API (بدون كاش) لو GITHUB_TOKEN موجود، وإلا من الرابط العام.
- التحقق بخطوتين: TG_2FA_PASSWORD (أو TG_PASSWORD).
"""
from __future__ import annotations

import asyncio
import base64
import json
import os
import re
import sys
import time
import urllib.request
from pathlib import Path

sys.path.insert(0, str(Path(__file__).resolve().parent))

from tg_userbot_goals import _api, gh_output, load_state, save_state  # noqa: E402

CODE_PATH = "tg_code.txt"
CODE_BRANCH = "tg-code"
CODE_REPO = os.environ.get("GITHUB_REPOSITORY") or "Abu3obida10/Saqoula-TV"


def _gh_request(url: str, method: str = "GET", payload: dict | None = None):
    token = os.environ.get("GITHUB_TOKEN") or os.environ.get("GH_TOKEN") or ""
    headers = {"User-Agent": "pally-userbot", "Accept": "application/vnd.github+json"}
    if token:
        headers["Authorization"] = f"Bearer {token}"
    data = None
    if payload is not None:
        data = json.dumps(payload).encode("utf-8")
        headers["Content-Type"] = "application/json"
    req = urllib.request.Request(url, data=data, method=method, headers=headers)
    with urllib.request.urlopen(req, timeout=15) as response:
        return json.loads(response.read().decode("utf-8", "ignore"))


def _fetch_code_public(code_url: str) -> str:
    sep = "&" if "?" in code_url else "?"
    url = code_url + sep + f"t={int(time.time() * 1000)}"
    req = urllib.request.Request(
        url,
        headers={"Cache-Control": "no-cache", "Pragma": "no-cache", "User-Agent": "pally-userbot"},
    )
    try:
        with urllib.request.urlopen(req, timeout=15) as response:
            text = response.read().decode("utf-8", "ignore")
    except Exception:  # noqa: BLE001 — الملف لسه مش موجود أو الشبكة
        return ""
    match = re.search(r"\d{4,7}", text)
    return match.group(0) if match else ""


def _api_code_file() -> tuple[str, str | None]:
    """(الكود، sha الملف) من GitHub Contents API — بدون كاش."""
    url = (
        f"https://api.github.com/repos/{CODE_REPO}/contents/{CODE_PATH}"
        f"?ref={CODE_BRANCH}&t={int(time.time() * 1000)}"
    )
    try:
        data = _gh_request(url)
    except Exception:  # noqa: BLE001 — 404 يعني مفيش ملف/كود
        return "", None
    if not isinstance(data, dict) or "content" not in data:
        return "", None
    try:
        text = base64.b64decode(data.get("content") or "").decode("utf-8", "ignore")
    except Exception:  # noqa: BLE001
        text = ""
    match = re.search(r"\d{4,7}", text)
    return (match.group(0) if match else ""), data.get("sha")


def _clear_code_file() -> None:
    """تحديث tg_code.txt لنص فاضي بعد قراءة الكود عشان ما يتقريش تاني."""
    try:
        url = f"https://api.github.com/repos/{CODE_REPO}/contents/{CODE_PATH}?ref={CODE_BRANCH}"
        data = _gh_request(url)
        if not isinstance(data, dict) or not data.get("sha"):
            return
        _gh_request(
            f"https://api.github.com/repos/{CODE_REPO}/contents/{CODE_PATH}",
            method="PUT",
            payload={
                "message": "tg code: consumed",
                "content": "",
                "sha": data["sha"],
                "branch": CODE_BRANCH,
            },
        )
    except Exception:  # noqa: BLE001 — لو فشل التنظيف مش قاتل
        pass


def _fetch_code(code_url: str) -> str:
    if os.environ.get("GITHUB_TOKEN") or os.environ.get("GH_TOKEN"):
        code, _sha = _api_code_file()
        return code
    return _fetch_code_public(code_url)


async def wait_login() -> int:
    from telethon import TelegramClient
    from telethon.errors import (
        ApiIdInvalidError,
        FloodWaitError,
        PasswordHashInvalidError,
        PhoneCodeExpiredError,
        PhoneCodeInvalidError,
        SessionPasswordNeededError,
    )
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
        except Exception:  # noqa: BLE001 — جلسة قديمة فاسدة: نكمل
            pass
        finally:
            try:
                await client.disconnect()
            except Exception:  # noqa: BLE001
                pass

    code_url = (
        os.environ.get("TG_CODE_URL")
        or "https://raw.githubusercontent.com/Abu3obida10/Saqoula-TV/tg-code/tg_code.txt"
    )
    wait_seconds = int(os.environ.get("TG_CODE_WAIT") or "900")
    poll_seconds = int(os.environ.get("TG_CODE_POLL") or "10")

    # أي كود موجود قبل إرسال الكود الجديد يتجاهل ويتفضّى الملف
    baseline = await asyncio.to_thread(_fetch_code, code_url)
    if baseline:
        await asyncio.to_thread(_clear_code_file)
        print("stale_code_ignored: فضّيت الكود القديم من tg_code.txt")

    client = TelegramClient(StringSession(), api_id, api_hash, connection_retries=3, timeout=30)
    await client.connect()
    tried: set[str] = {baseline} if baseline else set()
    try:
        try:
            sent = await client.send_code_request(phone)
            phone_code_hash = sent.phone_code_hash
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

        # نفس الجلسة بتتحفظ فورًا للاحتياط وتفضل مفتوحة طول الانتظار
        save_state(
            {"phone": phone, "phone_code_hash": phone_code_hash, "pending_session": client.session.save()}
        )
        print(f"code_sent: اتبعت الكود — مستني الكود في tg_code.txt (لمدة {wait_seconds} ثانية)")
        gh_output(status="code_sent")

        deadline = time.monotonic() + wait_seconds
        while time.monotonic() < deadline:
            code = await asyncio.to_thread(_fetch_code, code_url)
            if code and code not in tried:
                tried.add(code)
                await asyncio.to_thread(_clear_code_file)
                print("code_found: اتقري كود جديد من الملف")
                try:
                    await client.sign_in(phone=phone, code=code, phone_code_hash=phone_code_hash)
                except SessionPasswordNeededError:
                    try:
                        save_state({"phone": phone, "pending_session": client.session.save()})
                    except Exception:  # noqa: BLE001
                        pass
                    password = os.environ.get("TG_2FA_PASSWORD") or os.environ.get("TG_PASSWORD") or ""
                    if not password:
                        print("needs_2fa: الحساب عليه كلمة سر خطوتين — محتاج TG_2FA_PASSWORD")
                        gh_output(status="needs_2fa")
                        return 4
                    try:
                        await client.sign_in(password=password)
                    except PasswordHashInvalidError:
                        print("2fa_invalid: كلمة سر التحقق بخطوتين غلط")
                        gh_output(status="2fa_invalid")
                        return 9
                    except FloodWaitError as error:
                        print(f"flood_wait: {error.seconds}s")
                        gh_output(status=f"flood_wait:{error.seconds}")
                        return 5
                except PhoneCodeInvalidError:
                    print("code_invalid: الكود غلط — مستني كود جديد")
                    gh_output(status="code_invalid")
                    continue
                except PhoneCodeExpiredError:
                    print("code_expired: الكود خلص — هبعت كود جديد بنفس الجلسة")
                    try:
                        sent = await client.send_code_request(phone)
                        phone_code_hash = sent.phone_code_hash
                        save_state(
                            {
                                "phone": phone,
                                "phone_code_hash": phone_code_hash,
                                "pending_session": client.session.save(),
                            }
                        )
                        print("code_resent")
                        gh_output(status="code_sent")
                    except Exception as error:  # noqa: BLE001
                        print(f"resend_failed: {type(error).__name__}")
                        return 7
                    continue
                except FloodWaitError as error:
                    print(f"flood_wait: {error.seconds}s")
                    gh_output(status=f"flood_wait:{error.seconds}")
                    return 5
                except ApiIdInvalidError:
                    print("api_id_invalid")
                    return 6
                except Exception as error:  # noqa: BLE001
                    print(f"sign_in_failed: {type(error).__name__}: {error}")
                    gh_output(status="code_invalid")
                    continue
                if not await client.is_user_authorized():
                    print("login_failed")
                    return 3
                session_str = client.session.save()
                save_state({"phone": phone, "session": session_str})
                print("login_ok")
                gh_output(status="login_ok")
                return 0
            await asyncio.sleep(poll_seconds)

        print("wait_timeout: الكود موصلش في الوقت المحدد")
        gh_output(status="wait_timeout")
        return 8
    finally:
        try:
            await client.disconnect()
        except Exception:  # noqa: BLE001
            pass


def _parse_folder_args() -> tuple[str, str]:
    import argparse

    parser = argparse.ArgumentParser(description="يبعت كود تيليجرام ويسجّل الدخول في نفس الجلسة")
    parser.add_argument(
        "--folder",
        default=os.environ.get("TG_USERBOT_FOLDER") or "",
        help="اسم فولدر تيليجرام اللي السحب هيشتغل عليه بعد الدخول (مثلاً Gool)",
    )
    parser.add_argument(
        "--folder-id",
        default=os.environ.get("TG_USERBOT_FOLDER_ID") or "",
        help="folder id احتياطي لو اسم الفولدر مش مطابق",
    )
    args, _unknown = parser.parse_known_args()
    return (args.folder or "", args.folder_id or "")


if __name__ == "__main__":
    _folder, _folder_id = _parse_folder_args()
    if _folder or _folder_id:
        print(f"folder_target: {_folder or _folder_id}")
    sys.exit(asyncio.run(wait_login()))
