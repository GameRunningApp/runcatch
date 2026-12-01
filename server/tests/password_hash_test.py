# [로그인 다른 기기] 서버 비밀번호 해시 테스트 (DB 없이 실행)
# 실행 (server 폴더에서): venv/bin/python -m tests.password_hash_test
"""services.passwords 가 앱 PasswordHash.java 와 같은 형식 · 결과를 내는지 확인한다."""
import hashlib

from services.passwords import check_password, hash_password


def test_hash_and_check():
    stored = hash_password("runcatch123")
    parts = stored.split("$")
    assert parts[0] == "pbkdf2" and parts[1] == "10000", stored
    assert len(parts[2]) == 32 and len(parts[3]) == 64, stored   # 솔트 16바이트, 해시 32바이트 (hex)
    assert check_password("runcatch123", stored)
    assert not check_password("runcatch124", stored)


def test_salt_differs():
    # 같은 비밀번호라도 솔트가 달라 저장 값이 매번 다름
    assert hash_password("runcatch123") != hash_password("runcatch123")


def test_bad_values():
    assert not check_password("runcatch123", None)          # 간편 로그인 계정 (비밀번호 없음)
    assert not check_password("", hash_password("a1234567"))
    assert not check_password("runcatch123", "runcatch123")  # 예전 평문 형식
    assert not check_password("runcatch123", "pbkdf2$x$zz$zz")


def test_matches_app_format():
    # 앱 PasswordHash.java : PBKDF2WithHmacSHA1, 10000회, 256비트 → 같은 솔트면 같은 해시
    salt = bytes(range(16))
    expected = hashlib.pbkdf2_hmac("sha1", b"runcatch123", salt, 10000, 32).hex()
    stored = f"pbkdf2$10000${salt.hex()}${expected}"
    assert check_password("runcatch123", stored)


if __name__ == "__main__":
    for name, fn in list(globals().items()):
        if name.startswith("test_"):
            fn()
            print("OK", name)
    print("모든 테스트 통과")
