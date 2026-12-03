"""비밀번호 찾기 API. 메일 인증번호 → 1회용 reset_token → 새 비밀번호.

request : 6자리 인증번호를 만들어 해시로 저장하고 메일로 보냄 (10분 유효)
verify  : 인증번호 확인 → reset_token 발급. 5번 틀리면 만료까지 잠금
confirm : reset_token이 맞을 때만 비밀번호 변경 (토큰은 한 번 쓰면 지움)
"""
import hashlib
import hmac
import secrets
from datetime import timedelta

from fastapi import APIRouter, HTTPException

from config import now_kst
from db import db_cursor
from models import MailLookup, PasswordResetConfirm, PasswordResetVerify
from services.mail import send_mail
from services.passwords import hash_password

router = APIRouter()

VALID_FOR = timedelta(minutes=10)
RESEND_AFTER = timedelta(minutes=1)   # 메일 폭탄 방지
MAX_ATTEMPTS = 5

# 앱 PasswordReset이 이 detail 값으로 안내 문구를 고른다
USER_NOT_FOUND = "user_not_found"
TOO_SOON = "too_soon"
CODE_LOCKED = "code_locked"
CODE_EXPIRED = "code_expired"
WRONG_CODE = "wrong_code"
INVALID_TOKEN = "invalid_token"


def _hash(value: str) -> str:
    return hashlib.sha256(value.encode("utf-8")).hexdigest()


@router.post("/password-reset/request")
def request_code(body: MailLookup):
    now = now_kst()
    code = f"{secrets.randbelow(1_000_000):06d}"
    with db_cursor() as cur:
        cur.execute("SELECT user_id FROM `user` WHERE mail = %s", (body.mail,))
        if cur.fetchone() is None:
            raise HTTPException(status_code=404, detail=USER_NOT_FOUND)

        cur.execute(
            "SELECT expires_at, attempts FROM password_reset WHERE mail = %s FOR UPDATE",
            (body.mail,),
        )
        row = cur.fetchone()
        if row is not None and row["expires_at"] > now:
            # 잠긴 동안 새 번호를 받으면 시도 횟수가 0이 되어 잠금이 의미 없어짐
            if row["attempts"] >= MAX_ATTEMPTS:
                raise HTTPException(status_code=429, detail=CODE_LOCKED)
            if row["expires_at"] - VALID_FOR + RESEND_AFTER > now:
                raise HTTPException(status_code=429, detail=TOO_SOON)

        cur.execute(
            "REPLACE INTO password_reset (mail, code_hash, reset_token_hash, expires_at, attempts)"
            " VALUES (%s, %s, NULL, %s, 0)",
            (body.mail, _hash(code), now + VALID_FOR),
        )
        # 커밋 전에 보내서, 메일이 실패하면 저장도 롤백됨
        try:
            send_mail(
                body.mail,
                "[RUN CATCH] 비밀번호 찾기 인증번호",
                f"인증번호: {code}\n\n10분 안에 앱에 입력해 주세요.\n"
                "본인이 요청하지 않았다면 이 메일은 무시하셔도 됩니다.",
            )
        except Exception as error:
            print(f"[PasswordReset] 메일 발송 실패: {error}")
            raise HTTPException(status_code=503, detail="mail_failed") from error

    return {"expires_in": int(VALID_FOR.total_seconds())}


@router.post("/password-reset/verify")
def verify_code(body: PasswordResetVerify):
    now = now_kst()
    token = None
    error = None
    # 틀린 횟수는 저장돼야 하므로 HTTPException은 커밋 뒤에 던진다 (db_cursor는 예외 시 롤백)
    with db_cursor() as cur:
        cur.execute(
            "SELECT code_hash, expires_at, attempts FROM password_reset WHERE mail = %s FOR UPDATE",
            (body.mail,),
        )
        row = cur.fetchone()
        if row is None or row["code_hash"] is None or row["expires_at"] <= now:
            error = (400, CODE_EXPIRED)
        elif row["attempts"] >= MAX_ATTEMPTS:
            error = (429, CODE_LOCKED)
        elif not hmac.compare_digest(row["code_hash"], _hash(body.code)):
            cur.execute(
                "UPDATE password_reset SET attempts = attempts + 1 WHERE mail = %s", (body.mail,)
            )
            error = (429, CODE_LOCKED) if row["attempts"] + 1 >= MAX_ATTEMPTS else (400, WRONG_CODE)
        else:
            token = secrets.token_urlsafe(32)
            cur.execute(
                "UPDATE password_reset SET code_hash = NULL, reset_token_hash = %s, expires_at = %s"
                " WHERE mail = %s",
                (_hash(token), now + VALID_FOR, body.mail),
            )

    if error:
        raise HTTPException(status_code=error[0], detail=error[1])
    return {"reset_token": token}


@router.post("/password-reset/confirm")
def confirm(body: PasswordResetConfirm):
    with db_cursor() as cur:
        cur.execute(
            "SELECT mail FROM password_reset WHERE reset_token_hash = %s AND expires_at > %s FOR UPDATE",
            (_hash(body.reset_token), now_kst()),
        )
        row = cur.fetchone()
        if row is None:
            raise HTTPException(status_code=400, detail=INVALID_TOKEN)

        cur.execute(
            "UPDATE `user` SET password_hash = %s WHERE mail = %s",
            (hash_password(body.password), row["mail"]),
        )
        cur.execute("DELETE FROM password_reset WHERE mail = %s", (row["mail"],))

    return {"mail": row["mail"]}
