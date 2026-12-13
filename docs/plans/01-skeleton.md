# 1단계 저장소 뼈대 실행 계획

> 실행: 브리프 0.2절에 따라 관문 밖이므로 묻지 않고 같은 세션에서 직접 실행(executing-plans 방식). 끝에 별도 검토 1회.

**목표:** 빈 백엔드·웹 앱이 로컬에서 뜨고 CI를 통과한다(브리프 15절 1단계 완료 조건).

**구조:** 단일 저장소. `backend/`(Spring Boot, Gradle Kotlin DSL), `frontend/`(Vite + React + TS), `deploy/compose/`(MySQL, Redis, Mailpit, 로컬 전용). GitHub Actions가 PR마다 두 앱을 빌드·테스트하고 비밀 값을 검사한다.

**기술 (2026-12-13 Maven Central·npm에서 확인):** Java 25(LTS), Spring Boot 4.1.3, Gradle 9.x wrapper, MySQL 8.4(LTS), Redis 8, Flyway, Testcontainers(Boot 관리 버전), Node 22 LTS, Vite 8, React 19, TypeScript(템플릿 기본), Vitest, TanStack Query 5, React Router 8.

**명세:** `docs/PROJECT_BRIEF.md` 6, 7, 8, 13, 15절.

## 전역 제약

- 비밀 값은 저장소에 넣지 않는다. `.env.example`만 (8절).
- 커밋은 Conventional Commits (8절).
- 시각은 Asia/Seoul, 응답에 오프셋 (7.3절). JVM·DB 시간대 고정.
- 오류 응답은 RFC 9457 Problem Details (7.3절).
- Actuator는 health만 공개 (11절).
- 이미지는 arm64로도 빌드 가능해야 한다 (ADR-0007). 1단계는 로컬 Compose만이라 서버 이미지 빌드는 9단계.

## 검토 초점 (테스트로 고정할 것)

1. 시간대: 서버 기본 시간대가 UTC인 기계(CI)에서도 `Clock`이 Asia/Seoul로 동작한다 → `TimeConfigTest`.
2. 없는 주소: `/api/v1/없음`이 HTML이 아니라 Problem Details JSON(404)으로 온다 → `ProblemDetailsTest`.
3. Actuator 노출: `/actuator/env`, `/actuator/beans`가 열려 있지 않다 → `ActuatorExposureTest`.
4. DB 연결: Flyway가 빈 MySQL에 기준 마이그레이션을 적용하고 앱이 뜬다 → Testcontainers `ApplicationIT`.
5. 웹: API 오류 시 화면이 하얗게 죽지 않는다 → 3단계 상태 화면에서. 1단계는 앱 셸 렌더 테스트만.

---

### 작업 1: 백엔드 뼈대

**파일:** `backend/settings.gradle.kts`, `backend/build.gradle.kts`, `backend/gradle/wrapper/*`, `backend/src/main/java/kr/yeollimpyo/Application.java`, `common/time/TimeConfig.java`, `common/error/GlobalExceptionHandler.java`, `src/main/resources/application.yml`, `db/migration/V1__baseline.sql`, 테스트 4개.

**인터페이스:**
- 만든다: `Clock` 빈(Asia/Seoul), `GET /actuator/health`, `GET /api/v1/ping` → `{"status":"ok","serverTime":"...+09:00"}`
- 패키지 루트 `kr.yeollimpyo` (서비스 이름 열림표. 이름은 `app.name` 설정 한 곳)

- [ ] 실패하는 테스트: `TimeConfigTest.clockZoneIsSeoul()` → `clock.getZone() == ZoneId.of("Asia/Seoul")`
- [ ] 실패하는 테스트: `PingControllerTest.pingReturnsSeoulOffset()` → 고정 Clock 2026-12-13T00:00Z, 응답 `serverTime == "2026-12-13T09:00:00+09:00"`
- [ ] 실패하는 테스트: `ProblemDetailsTest.unknownPathReturnsProblemJson()` → 404, `Content-Type: application/problem+json`, 스택 추적 없음
- [ ] 실패하는 테스트: `ActuatorExposureTest` → `/actuator/health` 200, `/actuator/env` 404
- [ ] 구현 후 `./gradlew test` 통과
- [ ] 통합 테스트 `ApplicationIT` (Testcontainers MySQL 8.4, Redis 8): 컨텍스트가 뜨고 `flyway_schema_history`에 V1이 있다. `./gradlew integrationTest`
- [ ] 커밋 `feat(backend): add Spring Boot skeleton with health and ping`

### 작업 2: 웹 뼈대

**파일:** `frontend/` (Vite react-ts 템플릿 정리), `src/app/App.tsx`, `src/app/router.tsx`, `src/app/queryClient.ts`, `src/shared/config/app.ts`(서비스 이름 한 곳), `src/shared/styles/tokens.css`(빈 자리), `src/app/App.test.tsx`

- [ ] 실패하는 테스트: `App.test.tsx` "서비스 이름과 하단 탭 4개(홈, 공모전, 축제, 내 정보)를 그린다"
- [ ] 구현: React Router 라우트 4개(빈 페이지), TanStack Query Provider, Vite 개발 서버 `/api` → `localhost:8080` 프록시
- [ ] `npm run lint && npm run typecheck && npm test && npm run build` 통과
- [ ] 커밋 `feat(frontend): add React app shell`

### 작업 3: 로컬 Compose

**파일:** `deploy/compose/docker-compose.yml`, `deploy/compose/.env.example`, `deploy/compose/mysql/conf.d/my.cnf`(utf8mb4, Asia/Seoul)

- [ ] 서비스: `mysql:8.4`, `redis:8`, `axllent/mailpit`. 포트는 127.0.0.1에만 묶는다. 볼륨 이름 고정.
- [ ] 확인: `docker compose up -d` 후 세 서비스 healthy, 백엔드 `bootRun`이 붙어 `/actuator/health` UP
- [ ] 커밋 `chore(deploy): add local compose for mysql, redis, mailpit`

### 작업 4: CI

**파일:** `.github/workflows/ci.yml`, `.gitignore`, `.gitleaks.toml`(필요 시)

- [ ] 잡: `backend`(setup-java 25 temurin, `./gradlew build integrationTest`), `frontend`(Node 22, lint·typecheck·test·build), `secrets`(gitleaks)
- [ ] 정적 분석(SonarCloud)·의존성 점검(OWASP Dependency-Check)은 계정·토큰이 필요해 11단계에 넣는다(USER_TODO). 결정 기록.
- [ ] 확인: PR에서 세 잡이 초록
- [ ] 커밋 `ci: add build, test and secret scan workflow`

### 작업 5: 문서

- [ ] `CLAUDE.md` 명령 채우기, `docs/notes/libraries.md`, ADR(Spring Boot 4 선택), `docs/study/01-skeleton.md`, `docs/STATUS.md`
- [ ] 커밋 `docs: stage 1 status, study notes, ADR`
