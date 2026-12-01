# [로그인 다른 기기] 비밀번호를 서버에도 해시로 저장하려고 추가
"""비밀번호 해시. 앱 core PasswordHash.java와 같은 형식을 쓴다.

저장 형식: "pbkdf2$반복횟수$솔트(hex)$해시(hex)" (PBKDF2-HMAC-SHA1, 256비트)
→ 서버에서 만든 해시를 앱 PasswordHash.matches()로도 확인할 수 있다.
"""
import hashlib
import hmac
import os

ITERATIONS = 10000
SALT_BYTES = 16
KEY_BYTES = 32  # 256비트


def hash_password(password: str) -> str:
    salt = os.urandom(SALT_BYTES)
    derived = hashlib.pbkdf2_hmac("sha1", password.encode("utf-8"), salt, ITERATIONS, KEY_BYTES)
    return f"pbkdf2${ITERATIONS}${salt.hex()}${derived.hex()}"


def check_password(password: str, stored) -> bool:
    """저장된 값이 없거나(간편 로그인 계정) 형식이 다르면 False"""
    if not password or not stored:
        return False
    parts = stored.split("$")
    if len(parts) != 4 or parts[0] != "pbkdf2":
        return False
    try:
        iterations = int(parts[1])
        salt = bytes.fromhex(parts[2])
        expected = bytes.fromhex(parts[3])
    except ValueError:
        return False
    actual = hashlib.pbkdf2_hmac("sha1", password.encode("utf-8"), salt, iterations, len(expected))
    # 비교 시간이 내용에 따라 달라지지 않도록 compare_digest 사용
    return hmac.compare_digest(actual, expected)
