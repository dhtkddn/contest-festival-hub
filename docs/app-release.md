# Android 앱 만들기와 출시 절차

결정과 이유는 ADR-0023. 여기는 "무엇을 어떤 순서로 누가 하는가"만 적는다. **비밀번호, 키 파일, `google-services.json`은 저장소와 대화에 올리지 않는다.**

## 준비 (한 번)

1. Node 24 이상, JDK 21 이상, Android Studio(SDK 포함)를 설치한다.
2. Firebase(USER_TODO U8): 프로젝트를 만들고 Android 앱을 패키지 이름 `kr.yeollimpyo.app`으로 등록한다.
   - 내려받은 `google-services.json`을 `mobile/android/app/`에 둔다(저장소에는 올라가지 않는다).
   - 프로젝트 설정 → 서비스 계정 → 새 비공개 키 만들기로 받은 JSON 파일을 **서버**에 두고, 서버 환경 변수 `FCM_CREDENTIALS_FILE`에 그 경로를 적는다. 파일 권한은 서버 계정만 읽게(`chmod 600`).
3. 서명 키(U13): `mobile/scripts/make-keystore.sh`를 실행한다. 비밀번호는 실행 중에 직접 넣는다. 만든 `.jks` 파일과 비밀번호를 저장소 밖 두 군데 이상에 보관한다.
4. `frontend/.env.app.example`을 `frontend/.env.app.local`로 복사해 서버 주소를 채운다. 2번의 `google-services.json`을 넣었으면 `VITE_PUSH_ENABLED=true`로 바꾼다. **그 파일 없이 true로 만들면 알림을 허용하는 순간 앱이 꺼진다.** false면 앱은 알림 권한을 묻지 않는다.
5. 카카오 개발자 콘솔의 플랫폼(Web)에 `https://localhost`를 더한다(앱 화면의 주소).

## 확인용 APK (서명 없이)

```bash
cd frontend && npm ci && npm run build:app
cd ../mobile/android && ./gradlew assembleDebug
# 결과: app/build/outputs/apk/debug/app-debug.apk
```

GitHub의 CI(android 작업)도 같은 APK를 만들어 14일 동안 산출물로 둔다. 다만 CI의 APK에는 서버 주소와 `google-services.json`이 없어서 화면만 뜨고 로그인과 푸시는 되지 않는다.

## 스토어용 AAB (서명)

```bash
cd frontend && npm run build:app
cd ../mobile/android
export ANDROID_KEYSTORE_FILE=/저장소 밖 경로/yeollimpyo-upload.jks
export ANDROID_KEY_ALIAS=yeollimpyo-upload
read -rs ANDROID_KEYSTORE_PASSWORD && export ANDROID_KEYSTORE_PASSWORD   # 화면에 보이지 않게 입력
read -rs ANDROID_KEY_PASSWORD && export ANDROID_KEY_PASSWORD
APP_VERSION_CODE=1 APP_VERSION_NAME=1.0.0 ./gradlew bundleRelease
# 결과: app/build/outputs/bundle/release/app-release.aab
```

- 올릴 때마다 `APP_VERSION_CODE`를 1씩 올린다. 같은 숫자는 Play가 받지 않는다.
- 네 환경 변수 중 하나라도 없으면 서명하지 않은 채 만들어진다(Play가 거절한다).
- 스토어 심사가 늦어지면: 같은 값으로 `./gradlew assembleRelease`를 돌려 서명한 APK를 만들고 웹에서 직접 내려받게 할 수 있다(브리프 10절).

## 기기에서 확인할 것 (7단계 완료 조건)

실기기나 에뮬레이터에 확인용 APK를 설치하고(서버 주소와 `google-services.json`을 넣어 만든 것) 차례로 본다. 안 되는 항목은 번호와 함께 알려 주면 된다.

1. 앱이 뜨고 시작 화면이 주황 바탕에 "열" 글자다. 위쪽 상태 표시줄과 아래쪽 내비게이션 바에 화면이 가려지지 않는다.
2. 공모전 목록 → 상세 → 기기 뒤로 가기로 목록에 돌아온다. 첫 화면에서 뒤로 가기를 누르면 앱이 내려간다.
3. 상세의 "신청하러 가기"가 기기 브라우저(Chrome)에서 열린다.
4. 로그인한다. 앱을 완전히 끄고 다시 켜도 로그인이 유지된다. **(쿠키 방식 확인. 안 되면 ADR-0023의 대안으로 바꾼다.)**
5. 처음 찜할 때 알림 권한 창이 뜬다(앱을 열자마자 뜨면 안 된다). 허용한다.
6. Firebase 콘솔 → Messaging → 테스트 메시지로 이 기기에 보낸다. 알림이 온다.
7. 서버에서 `send-notifications` 명령(CLAUDE.md)을 돌려 찜 알림이 푸시로 온다. 알림을 누르면 내 달력이 열린다.
8. 축제 → 내 주변을 누를 때 위치 권한 창이 뜬다. 지도가 보인다(카카오 도메인 등록 뒤).
9. 로그아웃한 뒤 같은 명령을 다시 돌려도 이 기기에 알림이 오지 않는다.

## Play Console (U7, U10)

- 개인 계정은 비공개 테스트에 테스터 12명이 14일 연속 참여해야 프로덕션 신청을 할 수 있다(2026-12-13 확인, USER_TODO).
- 스토어 소개 문구 초안은 `docs/store-listing.md`. 스크린샷은 실기기 확인 뒤에 찍는다.
- 개인정보 처리방침 주소가 필요하다(`/privacy`, 본문은 9단계).
