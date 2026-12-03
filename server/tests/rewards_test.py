"""주간 페이스 갱신 판정의 주 시작(월요일 0시, KST) 계산."""
from datetime import datetime

from config import KST
from services.rewards import week_start_ms


def ms(*args):
    return int(datetime(*args, tzinfo=KST).timestamp() * 1000)


def test_week_start_is_monday_midnight_kst():
    monday = ms(2026, 11, 30)
    assert week_start_ms(ms(2026, 11, 30, 0, 0)) == monday
    assert week_start_ms(ms(2026, 12, 3, 15, 30)) == monday   # 목요일
    assert week_start_ms(ms(2026, 12, 6, 23, 59)) == monday   # 일요일 밤
    assert week_start_ms(ms(2026, 12, 7, 0, 0)) == ms(2026, 12, 7)  # 다음 월요일
