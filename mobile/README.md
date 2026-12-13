# mobile

Capacitor로 웹(`frontend/dist`)을 감싼 Android 앱. 설정은 `frontend/capacitor.config.ts`, Android 프로젝트는 `mobile/android/`.

- 만들기와 출시 절차: `docs/app-release.md`
- 결정과 이유: `docs/decisions/0023-android-app.md`
- 저장소에 넣지 않는 것: 서명 키(`*.jks`), `app/google-services.json`, `frontend/.env.app.local`
