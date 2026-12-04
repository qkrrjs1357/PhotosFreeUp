# 포토 공간 확보 (Google Pixel 1 / Android 10)

정해진 주기마다 구글 포토를 열어
**프로필 아이콘 → "이 기기의 여유 공간 확보" → "OO GB 확보"** 를 대신 눌러 주는 앱입니다.

## 설치 (폰에서 바로)
픽셀1에서 이 링크를 누르면 바로 받아집니다:
https://github.com/qkrrjs1357/PhotosFreeUp/releases/latest/download/PhotosFreeUp.apk

## 직접 빌드 (선택, 맥에서 Android Studio)
1. Android Studio 설치 → `Open`으로 이 폴더(PhotosFreeUp) 열기
2. Gradle 동기화가 끝날 때까지 대기 (처음엔 몇 분 걸림)
3. 메뉴 `Build > Build App Bundle(s) / APK(s) > Build APK(s)`
4. 생성 위치: `app/build/outputs/apk/debug/app-debug.apk`

## 폰에 설치
- 방법 A: USB 연결 + 폰에서 USB 디버깅 켜기 → Android Studio의 ▶ Run 버튼
- 방법 B: `app-debug.apk`를 폰으로 옮겨서 파일 앱에서 열기 (출처를 알 수 없는 앱 설치 허용 필요)

## 처음 설정
1. 앱 실행 → **접근성 설정 열기** → '포토 공간 확보' 켜기
2. 언제 실행할지 선택: 일정 간격(분·시간·일 자유), 매일 정해진 시각, 매주 요일·시각
3. **지금 한 번 실행해 보기**로 테스트 → 아래 '마지막 실행' 기록 확인

## 동작 방식
- 예약 시각에 화면이 꺼져/잠겨 있으면 → 다음에 잠금 해제할 때 3초 뒤 실행
- 구글 포토가 잠깐 열렸다가 자동으로 홈 화면으로 돌아감
- 결과는 알림과 앱 화면의 기록으로 확인

## 안 될 때
실패하면 앱 화면 '마지막 실행' 기록에 **어느 단계에서 멈췄는지 + 그때 화면에 있던 문구**가 남습니다.
구글 포토 업데이트로 문구가 바뀐 경우 `FreeUpService.java` 상단의 단어 목록
(`MENU_WORDS`, `AVATAR_WORDS`, `BUTTON_WORDS` 등)만 고치면 됩니다.
