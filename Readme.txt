==============================================================
 런캐치 RunCatch - 2026 모바일프로그래밍 02분반 3팀
 팀원
   - 조성민 : 소프트웨어학부 20223141 (팀장 · SM)
   - 이천홍 : 소프트웨어학부 20252354
   - 쿠르만벡 : 소프트웨어학부 20252365
   - 김시연 : 글로벌커뮤니케이션 영어전공 20230074
   - 윤현수 : 소프트웨어학부 20233071
   - 테물렌 : 소프트웨어학부 20243617
==============================================================

[1] 소스 코드 (GitHub)
--------------------------------------------------------------
- 저장소 : https://github.com/GameRunningApp/runcatch
- 기본 브랜치 : 구조  (저장소를 열면 바로 보이는 브랜치)
- 공개 저장소라 로그인 없이 열람 · 다운로드 가능
- 폴더 구성
    app/     안드로이드 앱 (화면 · 러닝 측정 · 커뮤니티 · 로그인)
    core/    공통 코드와 기기 DB (SQLite)
    server/  FastAPI 서버 (Python) + MySQL
    docs/    로그인 설명서 (docs/LOGIN_README.md)

[2] 앱 실행 영상 (YouTube)
--------------------------------------------------------------
- https://youtu.be/5larEP5VR-Q

[3] 팀 노션 (회의록 · 결과물 및 문제해결 · 피드백)
--------------------------------------------------------------
- https://impossible-actor-443.notion.site/3-42f4af3e927e80a3a2e5ff727ba45ff6
- 3~13주차 회의록, [문제해결] · [공유사항] · [목표선정 피드백] ·
  [Sprint별 피드백] 기록 (로그인 없이 열람 가능)

[4] UI 디자인 (피그마)
--------------------------------------------------------------
- https://www.figma.com/design/DjdWT0cltuPnnY28RYNboI/%EB%AA%A8%EB%B0%94%EC%9D%BC%ED%94%84%EB%A1%9C%EA%B7%B8%EB%9E%98%EB%B0%8D-UI?node-id=0-1
- 파일명 : 모바일프로그래밍 UI (앱 화면 구성 · 디자인 시안)

[5] 설치 (원스토어 출시 버전, 2026.12.4)
--------------------------------------------------------------
- 원스토어에서 "RunCatch" 검색 → RunCatch[캐릭터 수집 런닝앱]
- https://m.onestore.co.kr/v2/ko-kr/app/0001014138

[6] 개발 환경 · SDK 버전
--------------------------------------------------------------
안드로이드 앱
- 언어 : Java (Java 11), 화면 : XML
- compileSdk 37 / targetSdk 37 / minSdk 24 (Android 7.0 이상에서 실행)
- Android Gradle Plugin 9.4.1, Gradle 9.6.0
- 패키지명 : com.cookandroid.runcatch, 버전 1.0 (versionCode 1)
- 주요 라이브러리
    MapLibre Android SDK 13.6.1 (지도)
    Google Play Services Location 21.3.0 (GPS)
    Kakao SDK v2-user 2.26.0 (카카오 로그인)
    AndroidX Credentials 1.6.0 + Google ID 1.1.1 (구글 로그인)
    AppCompat 1.8.0, Material 1.14.0, ConstraintLayout 2.2.2,
    Emoji2 EmojiPicker 1.5.0

서버
- Python 3 + FastAPI, uvicorn, PyMySQL, numpy, scipy, APScheduler
  (server/requirements.txt)
- DB : MySQL 8
- 배포 : Oracle Cloud (Ubuntu 24.04), https://runcatch.duckdns.org
  → 앱은 이 서버에 바로 접속하므로, 앱만 실행해도 모든 기능이 동작함

[7] 소스로 실행하는 방법
--------------------------------------------------------------
1. git clone https://github.com/GameRunningApp/runcatch
2. Android Studio에서 runcatch 폴더를 열고 Gradle Sync
3. 기기(Android 7.0 이상) 또는 에뮬레이터를 고르고 Run(▶)
   - 카카오 · 구글 로그인 키와 팀 공용 디버그 서명(keystore/)이
     저장소에 들어 있어서 따로 설정할 필요 없음

[8] 실행할 때 참고할 내용
--------------------------------------------------------------
- 권한 : 처음 실행 시 "위치(정확한 위치)"와 "알림"을 허용해야
  러닝 측정과 백그라운드 측정 알림이 동작함
- 러닝 측정 : 러닝 중 앱을 내리거나 화면을 꺼도 측정이 계속되고,
  알림창에서 일시정지 · 다시 시작 가능
- 에뮬레이터에서 러닝 테스트 : Extended Controls → Location →
  GPX 경로 파일을 불러와 재생하면 실제로 달린 것처럼 측정됨
- 로그인 : 이메일 회원가입, 카카오, 구글 로그인 지원
    · 카카오 : 카카오톡이 없으면 카카오계정(웹) 로그인으로 넘어감
    · 구글 : Google Play 서비스가 있는 기기 · 에뮬레이터에서 동작
    · 비밀번호 찾기 : 가입한 메일로 6자리 인증번호 발송(10분 유효)
    · 같은 계정으로 다른 기기에서도 로그인 가능
- 테스트 계정 : 과제 제출용 Readme.txt에 따로 적음 (공개 저장소라 비밀번호는 올리지 않음)
  (커뮤니티 그룹에 참여돼 있어 피드 · 리그 · 레이드를 바로 볼 수 있음)
- 커뮤니티 : 최근 3개월 동안 3번 이상 달린 사용자가 그룹 배정 대상이며,
  매월 1일 05:00에 서버가 자동으로 그룹을 배정함
- 장소 캐릭터 판정 : 국민대 반경 약 10km 안의 지도 데이터 기준
  (공원 · 숲 · 하천 · 호수 등)

[9] 서버를 직접 실행하려면 (선택)
--------------------------------------------------------------
- 배포 서버를 쓰므로 필수는 아님. 로컬 실행 방법은 server/README.md 참고
  (MySQL 8 준비 → pip install -r requirements.txt
   → uvicorn main:app --reload → http://127.0.0.1:8000/docs)
- 이 경우 앱의 서버 주소(app/.../remote/RunCatchApi.java 의 BASE_URL)를
  로컬 주소로 바꿔야 함

[10] 관련 문서
--------------------------------------------------------------
- README.md : 기능 · 화면 구성 소개
- docs/LOGIN_README.md : 로그인 구조 · 키 설정
- server/README.md : 서버 구조 · API · 실행 방법
