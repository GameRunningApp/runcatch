# 여러 폰에서 같은 닉네임 · 이메일로 가입하지 못하게 하는 회원 등록 API
"""회원 등록 API. 닉네임 · 이메일이 서버 전체에서 겹치지 않게 한다."""
import uuid

import pymysql
from fastapi import APIRouter, HTTPException
from config import now_kst
from db import db_cursor
from models import UserCreate, NicknameUpdate, MailLookup, UserLogin, PasswordUpdate
from services.passwords import hash_password, check_password

router = APIRouter()

# 앱 SignUpActivity가 이 detail 값으로 어느 칸이 중복인지 구분한다
USER_ID_TAKEN = "user_id_taken"
NICKNAME_TAKEN = "nickname_taken"
MAIL_TAKEN = "mail_taken"


@router.post("/users", status_code=201)
def create_user(user: UserCreate):
    # 내부 사용자 식별자는 서버에서 UUID로 자동 생성
    user_id = uuid.uuid4().hex

    try:
        with db_cursor() as cur:
            cur.execute(
                "SELECT user_id, nickname, mail FROM `user` WHERE nickname = %s OR mail = %s",
                (user.nickname, user.mail),
            )
            rows = cur.fetchall()

            # 닉네임과 이메일 중복 여부 확인
            if any(row["nickname"] == user.nickname for row in rows):
                raise HTTPException(status_code=409, detail=NICKNAME_TAKEN)

            if any(row["mail"] == user.mail for row in rows):
                raise HTTPException(status_code=409, detail=MAIL_TAKEN)

            # 이메일 회원가입은 비밀번호를 해시로 저장 → 다른 기기에서도 POST /users/login으로 로그인
            password_hash = hash_password(user.password) if user.password else None
            cur.execute(
                "INSERT INTO `user` (user_id, nickname, mail, password_hash, created_at)"
                " VALUES (%s, %s, %s, %s, %s)",
                (user_id, user.nickname, user.mail, password_hash, now_kst()),
            )

    except pymysql.err.IntegrityError as error:
        error_message = str(error)

        # 동시 가입 등으로 발생한 DB 중복 오류 처리
        if "uq_user_nickname" in error_message:
            detail = NICKNAME_TAKEN
        elif "mail" in error_message:
            detail = MAIL_TAKEN
        else:
            detail = USER_ID_TAKEN

        raise HTTPException(status_code=409, detail=detail) from error

    return {
        "user_id": user_id,
        "nickname": user.nickname,
    }

INVALID_LOGIN = "invalid_login"
USER_NOT_FOUND = "user_not_found"


@router.post("/users/login")
def login(body: UserLogin):
    """
    이메일 로그인. 앱 기기 DB에 계정이 없어도(다른 기기에서 가입) 서버 기준으로 로그인한다.
    이메일 · 비밀번호 중 무엇이 틀렸는지는 알려주지 않는다.
    """
    with db_cursor() as cur:
        cur.execute(
            "SELECT user_id, nickname, password_hash FROM `user` WHERE mail = %s",
            (body.mail,),
        )
        row = cur.fetchone()

    if row is None or not check_password(body.password, row["password_hash"]):
        raise HTTPException(status_code=401, detail=INVALID_LOGIN)

    return {
        "user_id": row["user_id"],
        "nickname": row["nickname"],
    }


@router.post("/users/lookup")
def lookup_user(body: MailLookup):
    """
    간편 로그인(카카오 · 구글) : 다른 기기에서 이미 가입한 계정이 있는지 이메일로 찾는다.
    이메일은 개인정보라 URL 대신 body로 받는다.

    [테스트용] 지금은 이메일만으로 찾는다.
    TODO(배포): 카카오 · 구글 토큰을 받아 서버에서 진짜인지 확인한 뒤 찾도록 바꿔야 함
    """
    with db_cursor() as cur:
        cur.execute(
            "SELECT user_id, nickname FROM `user` WHERE mail = %s",
            (body.mail,),
        )
        row = cur.fetchone()

    if row is None:
        raise HTTPException(status_code=404, detail=USER_NOT_FOUND)

    return {
        "user_id": row["user_id"],
        "nickname": row["nickname"],
    }


@router.put("/users/{user_id}/password")
def update_password(user_id: str, body: PasswordUpdate):
    """
    설정 화면 비밀번호 변경. 지금 비밀번호가 맞을 때만 바꾼다.
    서버 비밀번호가 없는 계정(예전 계정 · 간편 로그인)은 401 → 비밀번호 찾기(메일 인증)로 설정
    """
    with db_cursor() as cur:
        cur.execute("SELECT password_hash FROM `user` WHERE user_id = %s FOR UPDATE", (user_id,))
        row = cur.fetchone()
        if row is None:
            raise HTTPException(status_code=404, detail=USER_NOT_FOUND)
        if not check_password(body.current_password, row["password_hash"]):
            raise HTTPException(status_code=401, detail=INVALID_LOGIN)
        cur.execute(
            "UPDATE `user` SET password_hash = %s WHERE user_id = %s",
            (hash_password(body.password), user_id),
        )

    return {"user_id": user_id}


@router.put("/users/{user_id}/nickname")
def update_nickname(user_id: str, nickname_data: NicknameUpdate):
    try:
        with db_cursor() as cur:
            # 사용자 존재 여부 확인
            cur.execute(
                "SELECT user_id FROM `user` WHERE user_id = %s",
                (user_id,),
            )
            if cur.fetchone() is None:
                raise HTTPException(status_code=404, detail="user_not_found")

            # 다른 사용자의 닉네임과 중복되는지 확인
            cur.execute(
                "SELECT user_id FROM `user` WHERE nickname = %s AND user_id != %s",
                (nickname_data.nickname, user_id),
            )
            if cur.fetchone() is not None:
                raise HTTPException(status_code=409, detail=NICKNAME_TAKEN)

            # 닉네임만 변경
            cur.execute(
                "UPDATE `user` SET nickname = %s WHERE user_id = %s",
                (nickname_data.nickname, user_id),
            )

    except pymysql.err.IntegrityError as error:
        raise HTTPException(status_code=409, detail=NICKNAME_TAKEN) from error

    return {
        "user_id": user_id,
        "nickname": nickname_data.nickname,
    }


@router.delete("/users/{user_id}")
def delete_user(user_id: str):
    """
    회원 탈퇴 API.

    [테스트용] 현재 인증 없이 user_id만으로 삭제한다.
    정식 출시 전 반드시 서버 인증을 적용해야 한다.
    """

    try:
        with db_cursor() as cur:
            # 1. 사용자 존재 여부 확인 및 행 잠금
            cur.execute(
                "SELECT user_id FROM `user` WHERE user_id = %s FOR UPDATE",
                (user_id,),
            )
            if cur.fetchone() is None:
                raise HTTPException(status_code=404, detail="user_not_found")

            # 2. 사용자가 속한 그룹 정보 조회
            cur.execute(
                """
                SELECT group_id, group_month
                FROM community_group_member
                WHERE user_id = %s
                FOR UPDATE
                """,
                (user_id,),
            )
            memberships = cur.fetchall()

            # 3. 사용자가 작성한 리액션 삭제
            cur.execute(
                "DELETE FROM run_reaction WHERE user_id = %s",
                (user_id,),
            )

            # 4. 사용자의 러닝 기록에 연결된 리액션 삭제
            cur.execute(
                """
                DELETE FROM run_reaction
                WHERE running_number IN (
                    SELECT running_number
                    FROM running_record
                    WHERE user_id = %s
                )
                """,
                (user_id,),
            )

            # 5. 사용자가 작성한 응원 삭제
            cur.execute(
                "DELETE FROM run_cheer WHERE user_id = %s",
                (user_id,),
            )

            # 6. 사용자의 러닝 기록에 연결된 응원 삭제
            cur.execute(
                """
                DELETE FROM run_cheer
                WHERE running_number IN (
                    SELECT running_number
                    FROM running_record
                    WHERE user_id = %s
                )
                """,
                (user_id,),
            )

            # 7. 러닝 기록 삭제
            cur.execute(
                "DELETE FROM running_record WHERE user_id = %s",
                (user_id,),
            )

            # 8. 보유 캐릭터 삭제
            cur.execute(
                "DELETE FROM user_character WHERE user_id = %s",
                (user_id,),
            )

            # 9. 그룹 멤버십 삭제
            cur.execute(
                "DELETE FROM community_group_member WHERE user_id = %s",
                (user_id,),
            )

            # 10. 영향을 받은 그룹의 인원수 갱신
            for membership in memberships:
                group_id = membership["group_id"]
                group_month = membership["group_month"]

                cur.execute(
                    """
                    SELECT COUNT(*) AS member_count
                    FROM community_group_member
                    WHERE group_id = %s AND group_month = %s
                    """,
                    (group_id, group_month),
                )
                member_count = cur.fetchone()["member_count"]

                if member_count == 0:
                    # 마지막 멤버가 탈퇴한 그룹은 레이드와 그룹 삭제
                    cur.execute(
                        """
                        DELETE FROM community_raid
                        WHERE group_id = %s AND group_month = %s
                        """,
                        (group_id, group_month),
                    )

                    cur.execute(
                        """
                        DELETE FROM community_group
                        WHERE group_id = %s AND group_month = %s
                        """,
                        (group_id, group_month),
                    )
                else:
                    cur.execute(
                        """
                        UPDATE community_group
                        SET member_count = %s
                        WHERE group_id = %s AND group_month = %s
                        """,
                        (member_count, group_id, group_month),
                    )

            # 11. 서버 사용자 정보 삭제
            cur.execute(
                "DELETE FROM `user` WHERE user_id = %s",
                (user_id,),
            )

    except pymysql.err.IntegrityError as error:
        raise HTTPException(
            status_code=409,
            detail="user_delete_conflict",
        ) from error

    return {
        "success": True,
        "user_id": user_id,
        "message": "user_deleted",
    }
