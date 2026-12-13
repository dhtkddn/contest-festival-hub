# CLAUDE.md

공모전·축제 모아보기 서비스. 전체 요구사항은 `docs/PROJECT_BRIEF.md`, 현재 상태는 `docs/STATUS.md`.

## 세션 시작

1. `docs/PROJECT_BRIEF.md`(0.1절 규칙)와 `docs/STATUS.md`를 읽는다.
2. `git status`, 최근 커밋으로 STATUS와 실제를 맞춘다.
3. 이번 세션 할 일 3~7개를 적고 시작한다.

## 명령

- 로컬 DB 등: `cd deploy/compose && cp .env.example .env`(값 채우기) → `docker compose up -d --wait`
- 백엔드 단위 테스트: `cd backend && ./gradlew test` / 통합(Docker 필요): `./gradlew integrationTest` / 전체: `./gradlew build`
- API 명세 다시 쓰기: `./gradlew integrationTest --tests '*OpenApiSpecIT' -DupdateOpenApi=true` → 웹 `npm run gen:api`
- 백엔드 실행: `cd backend && DB_PASSWORD=... APP_ENVIRONMENT=local API_DOCS_ENABLED=true ./gradlew bootRun` (8080, 명세 `/swagger-ui/index.html`). 기준 시각 고정: `APP_CLOCK_FIXED_INSTANT=2026-12-13T09:00:00+09:00`
- 로그인까지 로컬에서 쓰려면 백엔드 실행에 `AUTH_COOKIE_SECURE=false`를 더한다(http라서). 메일은 Mailpit(http://localhost:8025)에 쌓인다. `AUTH_JWT_SECRET`은 local이 아니면 필수(32바이트 이상)
- 회원 흐름 실제 확인(가입 → 메일 → 인증 → 찜 → 재설정 → 탈퇴): `cd frontend && node scripts/member-flow.mjs`
- 알림 흐름 실제 확인: `cd frontend && node scripts/notify-flow.mjs prepare` → 찜 알림 명령 `--app.command=send-notifications`(아래 초기 데이터와 같은 방식, 웹 서버와 같은 `AUTH_JWT_SECRET`·고정 시각을 줘야 수신 거부 링크가 맞는다) → `node scripts/notify-flow.mjs check`
- 관리자 만들기(직접 가입 없음): `ADMIN_PASSWORD='12자 이상' ./gradlew bootRun --args='--app.command=create-admin --app.admin.email=<이메일> --spring.main.web-application-type=none'` → 화면에 한 번 나오는 값을 인증 앱에 넣는다. 다시 만들 때는 `--app.admin.reset=true`. 로컬에서는 이 명령과 웹 서버에 같은 `AUTH_JWT_SECRET`을 준다
- 관리자 흐름 실제 확인: `cd frontend && ADMIN_EMAIL=... ADMIN_PASSWORD=... ADMIN_TOTP_SECRET=... node scripts/admin-flow.mjs` (관리자 화면은 http://localhost:5173/admin)
- 링크 점검 손으로 돌리기: `--app.command=check-links` (아래 초기 데이터와 같은 방식)
- 공유 미리보기 확인: `cd frontend && npm run build` 뒤 백엔드 실행에 `APP_WEB_INDEX_HTML=../frontend/dist/index.html` → `curl localhost:8080/contests/1`
- 초기 데이터: `./gradlew bootRun --args='--app.command=import-initial --spring.main.web-application-type=none'`
- 견본 공모전 200건 + 견본 축제 150건(local·staging만): `--app.command=generate-samples` (위와 같은 방식)
- 공공데이터 축제(전국문화축제표준데이터 CSV): `--app.command=import-festivals --app.import.file=<경로>` (위와 같은 방식)
- 지도 경로 다시 만들기: `cd frontend && npm run gen:map` (경계 파일은 `data/geo/README.md`). 아이콘·미리보기 이미지: `npm run gen:icons`
- 앱(Android, Node 24·JDK 21·Android SDK 필요): `cd frontend && cp .env.app.example .env.app.local`(값 채우기) → `npm run build:app` → `cd ../mobile/android && ./gradlew assembleDebug`. 서명한 AAB와 기기 점검표는 `docs/app-release.md`. 푸시를 보내려면 백엔드에 `FCM_CREDENTIALS_FILE=<서비스 계정 키 경로>`
- 부하 시험(k6, 가짜 자료 1만 건): `loadtest/README.md`. 시험용 회원·찜은 `--app.command=generate-loadtest`(환경 변수 `LOADTEST_PASSWORD`, local·staging만). 결과는 `docs/performance/README.md`
- 배포용 이미지: `docker buildx build -t yeollimpyo-api:dev --load .` (이미 만든 결과물을 끼우려면 `--build-context web=frontend/dist --build-context jar=<app.jar가 든 폴더>`)
- 점검용(staging)으로 전체 띄우기, 배포·되돌리기·백업·복구: `docs/deploy.md`의 "점검용 환경". 스크립트는 `deploy/scripts/`(`YLP_HOME`으로 폴더를 정한다). 장애 대응은 `docs/runbook.md`
- Grafana 대시보드 고치기: `deploy/grafana/make-dashboard.py`를 고치고 다시 실행
- 목록 캐시 끄기: `--app.cache.contest-list.enabled=false`(테스트는 기본으로 꺼져 있다)
- 웹: `cd frontend && npm ci && npm run dev` (5173, `/api`는 8080으로 프록시)
- 웹 확인: `npm run lint && npm run typecheck && npm test && npm run build`
- 비밀 값 검사: `docker run --rm -v "$PWD:/repo" zricethezav/gitleaks:v8.30.1 git /repo --redact`

## 폴더

- `backend/` Spring Boot, 도메인 패키지 안에서 api → application → domain → infra
- `frontend/` React + TS (app, pages, features, entities, shared)
- `mobile/` Capacitor, `deploy/` Compose·Nginx·Grafana·서버 스크립트, `loadtest/` k6, `data/` 초기 데이터
- `docs/` 문서. 결정은 `docs/decisions/`, 학습 문서는 `docs/study/`

## 규칙

- 테스트 먼저(TDD). 날짜 테스트는 `Clock` 고정.
- 커밋은 Conventional Commits, 기능 브랜치 → PR.
- 비밀 값은 저장소에 넣지 않는다. `.env.example`만.
- 견본 데이터(`is_sample`)는 prod에 넣지 않는다.
- 모르는 값은 지어내지 않는다(null).
- 라이브러리 사용 전 Context7로 현재 문서 확인, 메모는 `docs/notes/libraries.md`.
- 관문 A·B·C(브리프 0.2절)에서 멈추고 사용자 확인.
