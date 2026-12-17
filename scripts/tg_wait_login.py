#!/usr/bin/env python3
"""tg_wait_login.py — يبعت كود تيليجرام ويسجّل الدخول في نفس الجلسة ونفس الـrun.

المشكلة القديمة: send_code كان في run والـlogin في run تاني، فتيليجرام يرفض الكود
لأنه اتكتب من جلسة/جهاز مختلف عن اللي طلب الكود. هنا نفس الـTelegramClient بيفضل
مفتوح: يبعت الكود، يستنى الكود من ملف على GitHub (TG_CODE_URL) كل TG_CODE_POLL
ثانية لمدة TG_CODE_WAIT، وأول ما الكود يوصل يسجّل الدخول ويحفظ الجلسة مشفّرة.
"""
from __future__ import annotations

import asyncio
import os
import re
import sys
import time
import urllib.request
from pathlib import Path

sys.path.insert(0, str(Path(__file__).resolve().parent))

from tg_userbot_goals import _api, gh_output, load_state, save_state  # noqa: E402


def _fetch_code(code_url: str) -> str:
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


async def wait_login() -> int:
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
    wait_seconds = int(os.environ.get("TG_CODE_WAIT") or "480")
    poll_seconds = int(os.environ.get("TG_CODE_POLL") or "10")

    client = TelegramClient(StringSession(), api_id, api_hash, connection_retries=3, timeout=30)
    await client.connect()
    tried: set[str] = set()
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
        print(f"code_sent: اتبعت الكود — مستني الكود من {code_url} (لمدة {wait_seconds} ثانية)")
        gh_output(status="code_sent")

        deadline = time.monotonic() + wait_seconds
        while time.monotonic() < deadline:
            code = await asyncio.to_thread(_fetch_code, code_url)
            if code and code not in tried:
                tried.add(code)
                print(f"code_found: {code}")
                try:
                    await client.sign_in(phone=phone, code=code, phone_code_hash=phone_code_hash)
                except SessionPasswordNeededError:
                    password = os.environ.get("TG_PASSWORD") or ""
                    if not password:
                        save_state({"phone": phone, "pending_session": client.session.save()})
                        print("needs_2fa: الحساب عليه كلمة سر خطوتين — محتاج TG_PASSWORD")
                        gh_output(status="needs_2fa")
                        return 4
                    await client.sign_in(password=password)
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


if __name__ == "__main__":
    sys.exit(asyncio.run(wait_login()))
