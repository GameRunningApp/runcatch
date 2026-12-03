# main.py의 Pydantic 요청/응답 모델을 옮겨 옴. 회원 등록용 UserCreate 추가
"""API 요청/응답 모델."""
from datetime import date, datetime
from typing import Literal, Optional

from pydantic import BaseModel, Field


# 앱 RunningService.getFinalEnvironment()가 보내는 러닝 환경
Environment = Literal[
    "CITY",
    "PARK",
    "FOREST",
    "RIVER",
    "LAKE",
    "SPORTS_GROUND",
    "GREEN_SPACE",
    "MOUNTAIN",
    "WETLAND",
    "TRAIL"
]



MAIL_PATTERN = r"^[^@\s]+@[^@\s]+$"
# 앱 SignUpActivity 규칙과 같음 (8자 이상, 영문 + 숫자는 앱에서 검사)
PASSWORD_FIELD = dict(min_length=8, max_length=64)


class UserCreate(BaseModel):
    # 회원가입 시 화면에 표시할 닉네임과 이메일을 전달받음
    nickname: str = Field(min_length=2, max_length=10)
    mail: str = Field(min_length=3, max_length=255, pattern=MAIL_PATTERN)
    # 이메일 회원가입이면 비밀번호도 받아 서버에 해시로 저장 (간편 로그인은 None)
    password: Optional[str] = Field(default=None, **PASSWORD_FIELD)


class MailLookup(BaseModel):
    # 간편 로그인 : 다른 기기에서 가입한 계정이 있는지 이메일로 찾기
    mail: str = Field(min_length=3, max_length=255, pattern=MAIL_PATTERN)


class UserLogin(BaseModel):
    # 이메일 로그인 : 서버에 저장된 비밀번호 해시와 비교
    mail: str = Field(min_length=3, max_length=255)
    password: str = Field(min_length=1, max_length=64)


class PasswordUpdate(BaseModel):
    # 설정 화면 비밀번호 변경 (비밀번호 찾기는 /password-reset)
    current_password: str = Field(min_length=1, max_length=64)
    password: str = Field(**PASSWORD_FIELD)


class PasswordResetVerify(BaseModel):
    mail: str = Field(min_length=3, max_length=255, pattern=MAIL_PATTERN)
    code: str = Field(pattern=r"^\d{6}$")


class PasswordResetConfirm(BaseModel):
    reset_token: str = Field(min_length=1, max_length=100)
    password: str = Field(**PASSWORD_FIELD)


class RunCreate(BaseModel):
    user_id: str
    run_date: Optional[int] = None  # 러닝 시작 시각 (epoch ms). 없으면 서버가 받은 시각
    environment: Optional[Environment] = None  # 러닝 환경. 없으면 장소 캐릭터 판단 안 함
    distance: float = Field(ge=0)
    duration: float = Field(ge=0)
    pace: Optional[float] = None
    avg_speed: Optional[float] = None
    max_speed: Optional[float] = None


class Character(BaseModel):
    character_id: int
    name: str
    emoji: str
    category: str
    condition: str
    hint: str
    description: str
    required_distance: Optional[int] = None
    image_url: Optional[str] = None


class OwnedCharacter(Character):
    level: int
    exp: int
    is_main: bool
    acquired_at: datetime


class Run(RunCreate):
    running_number: int
    run_date: int
    new_characters: list[Character] = []


class Stats(BaseModel):
    user_id: str
    run_count: int
    total_distance: float
    total_duration: float
    main_character: Optional[OwnedCharacter] = None
    next_character: Optional[Character] = None


class DayDistance(BaseModel):
    day: date
    distance: float


class ReactionCreate(BaseModel):
    user_id: str  # 반응을 누른 사람
    emoji: str = Field(min_length=1, max_length=32)


class CheerCreate(BaseModel):
    user_id: str  # 응원을 보낸 사람


class ReactionCount(BaseModel):
    emoji: str
    count: int
    mine: bool  # user_id가 이 이모지를 눌렀는지 (칩 하늘색 표시용)


class RunReactions(BaseModel):
    running_number: int
    reactions: list[ReactionCount]
    cheer_count: int
    cheered_by_me: bool

class NicknameUpdate(BaseModel):
    # 닉네임 변경 시 새로운 닉네임 전달
    nickname: str = Field(min_length=2, max_length=10)
