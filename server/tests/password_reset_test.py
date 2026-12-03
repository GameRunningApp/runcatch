# 비밀번호 찾기 API 테스트 (MySQL 필요, 실제 메일은 보내지 않음)
# 실행 (server 폴더에서): venv/bin/python -m tests.password_reset_test
"""인증번호 발급 → 5번 틀리면 잠금 → 맞으면 토큰 → 토큰으로 비밀번호 변경 (토큰 1회용)."""
from fastapi import HTTPException

import routers.password_reset as reset
from config import now_kst
from db import db_cursor
from models import MailLookup, PasswordResetConfirm, PasswordResetVerify, PasswordUpdate
from routers.users import update_password
from schema import init_schema
from services.passwords import check_password

MAIL = "reset_test@runcatch.test"
sent = []
reset.send_mail = lambda to, subject, body: sent.append(body.split("인증번호: ")[1][:6])


def expect(status, detail, call):
    try:
        call()
    except HTTPException as e:
        assert (e.status_code, e.detail) == (status, detail), (e.status_code, e.detail)
        return
    raise AssertionError(f"{status} {detail} 이 나와야 함")


def setup():
    init_schema()
    with db_cursor() as cur:
        cur.execute("DELETE FROM password_reset WHERE mail = %s", (MAIL,))
        cur.execute("DELETE FROM `user` WHERE mail = %s", (MAIL,))
        cur.execute(
            "INSERT INTO `user` (user_id, nickname, mail, created_at) VALUES ('reset_test', 'resettest', %s, %s)",
            (MAIL, now_kst()),
        )


def run():
    setup()
    expect(404, reset.USER_NOT_FOUND, lambda: reset.request_code(MailLookup(mail="nobody@runcatch.test")))

    reset.request_code(MailLookup(mail=MAIL))
    expect(429, reset.TOO_SOON, lambda: reset.request_code(MailLookup(mail=MAIL)))
    code = sent[-1]
    wrong = f"{(int(code) + 1) % 1_000_000:06d}"
    for _ in range(4):
        expect(400, reset.WRONG_CODE, lambda: reset.verify_code(PasswordResetVerify(mail=MAIL, code=wrong)))
    expect(429, reset.CODE_LOCKED, lambda: reset.verify_code(PasswordResetVerify(mail=MAIL, code=wrong)))
    # 잠기면 맞는 번호도, 새 번호 요청도 거절
    expect(429, reset.CODE_LOCKED, lambda: reset.verify_code(PasswordResetVerify(mail=MAIL, code=code)))
    expect(429, reset.CODE_LOCKED, lambda: reset.request_code(MailLookup(mail=MAIL)))

    # 잠금 만료 → 새 번호 → 맞게 입력 → 토큰 (인증번호는 1회용)
    with db_cursor() as cur:
        cur.execute("UPDATE password_reset SET expires_at = %s WHERE mail = %s", (now_kst(), MAIL))
    reset.request_code(MailLookup(mail=MAIL))
    token = reset.verify_code(PasswordResetVerify(mail=MAIL, code=sent[-1]))["reset_token"]
    expect(400, reset.CODE_EXPIRED, lambda: reset.verify_code(PasswordResetVerify(mail=MAIL, code=sent[-1])))

    expect(400, reset.INVALID_TOKEN, lambda: reset.confirm(PasswordResetConfirm(reset_token="x", password="newpass123")))
    reset.confirm(PasswordResetConfirm(reset_token=token, password="newpass123"))
    with db_cursor() as cur:
        cur.execute("SELECT password_hash FROM `user` WHERE mail = %s", (MAIL,))
        assert check_password("newpass123", cur.fetchone()["password_hash"])
    # 설정 화면 변경은 지금 비밀번호가 맞아야만
    expect(401, "invalid_login", lambda: update_password(
        "reset_test", PasswordUpdate(current_password="wrong123", password="other123")))
    update_password("reset_test", PasswordUpdate(current_password="newpass123", password="other123"))
    with db_cursor() as cur:
        cur.execute("DELETE FROM `user` WHERE mail = %s", (MAIL,))
    expect(400, reset.INVALID_TOKEN, lambda: reset.confirm(PasswordResetConfirm(reset_token=token, password="other123")))
    print("password_reset_test OK")


if __name__ == "__main__":
    run()
