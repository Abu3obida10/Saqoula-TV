import pathlib


def rep(text, old, new, label):
    if text.count(old) != 1:
        raise SystemExit("anchor problem: " + label + " count=" + str(text.count(old)))
    return text.replace(old, new, 1)


p = pathlib.Path("scripts/tg_userbot_goals.py")
s = p.read_text(encoding="utf-8")

s = rep(s,
'''async def cmd_send_code() -> int:
    from telethon import TelegramClient
    from telethon.sessions import StringSession
''',
'''async def cmd_send_code() -> int:
    from telethon import TelegramClient
    from telethon.errors import ApiIdInvalidError, FloodWaitError
    from telethon.sessions import StringSession
''', "send_code imports")

s = rep(s,
'''    client = TelegramClient(StringSession(), api_id, api_hash, connection_retries=3, timeout=30)
    await client.connect()
    try:
        sent = await client.send_code_request(phone)
        phone_code_hash = sent.phone_code_hash
    finally:
        await client.disconnect()

    save_state({"phone": phone, "phone_code_hash": phone_code_hash})
    print("code_sent")
    gh_output(status="code_sent")
    return 0
''',
'''    client = TelegramClient(StringSession(), api_id, api_hash, connection_retries=3, timeout=30)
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
''', "send_code body")

s = rep(s,
'''    from telethon.errors import (
        PhoneCodeExpiredError,
        PhoneCodeInvalidError,
        SessionPasswordNeededError,
    )
''',
'''    from telethon.errors import (
        ApiIdInvalidError,
        FloodWaitError,
        PhoneCodeExpiredError,
        PhoneCodeInvalidError,
        SessionPasswordNeededError,
    )
''', "login imports")

s = rep(s,
'''    client = TelegramClient(StringSession(), api_id, api_hash, connection_retries=3, timeout=30)
    await client.connect()
    try:
        try:
            await client.sign_in(phone=phone, code=code, phone_code_hash=phone_code_hash)
        except SessionPasswordNeededError:
            password = os.environ.get("TG_PASSWORD") or ""
            if not password:
                print("needs_2fa: الحساب عليه كلمة سر خطوتين — محتاج TG_PASSWORD")
                return 4
            await client.sign_in(password=password)
        except (PhoneCodeInvalidError, PhoneCodeExpiredError) as error:
            print(f"code_rejected: {type(error).__name__}")
            return 3
        if not await client.is_user_authorized():
            print("login_failed")
            return 3
        session_str = client.session.save()
''',
'''    pending_session = state.get("pending_session") or ""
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
''', "login body")

p.write_text(s, encoding="utf-8")

w = pathlib.Path(".github/workflows/tg-userbot.yml")
y = w.read_text(encoding="utf-8")
y = rep(y,
'''      TG_AUTH_FILE: ".tg-auth/state.enc"
      TG_CODE: ${{ inputs.code }}
''',
'''      TG_AUTH_FILE: ".tg-auth/state.enc"
      TG_CODE: ${{ inputs.code }}
      TG_PASSWORD: ${{ secrets.TG_PASSWORD }}
''', "workflow env")
w.write_text(y, encoding="utf-8")
print("patched ok")
