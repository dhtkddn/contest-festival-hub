# 현재 상태

- 현재 단계: **3단계(디자인, 공모전 조회) 완료 → 관문 B에서 사용자 확인 대기**. 확인 전에는 4단계로 넘어가지 않고 3단계 PR도 합치지 않는다.
- 진행률: 3/12단계. 관문 A 통과(ADR-0014), 서비스 이름 열림표
- 마지막 갱신: 2026-12-13

## 이번 세션에서 끝낸 것 (확인한 방법)

### 3단계
- 공모전 조회 API(목록·상세·분야): `ContestQueryIT` 16개(같은 마감일 커서, 상금 모름 경계, 필터 조합, 검색어의 %, 잘못된 입력 400, 숨김 404, 목록 쿼리 6개 이하). 백엔드 전체 91개 통과.
- 상태·D-day 계산: 경계 사례 10개를 서버(`ContestPeriodTest`)와 웹(`contestPeriod.test.ts`)이 같은 표로 통과.
- API 명세 파일 고정(`OpenApiSpecIT`), 웹 타입 생성(`npm run gen:api`). 명세·Swagger는 운영 기본값에서 꺼짐(`ApplicationIT`).
- 시간대 버그 수정: `hibernate.jdbc.time_zone` 제거(UTC 서버에서 마감 시각이 9시간 밀림). 통합 테스트로 확인.
- 웹: 디자인 토큰(ADR-0017), 기본 컴포넌트, 홈·공모전 목록·상세, 축제 전국 지도 시안(ADR-0018). 웹 테스트 32개, lint·typecheck·build 통과.
- 실제 실행 확인: 로컬 Compose DB에 초기 데이터 + 견본 200건을 넣고 백엔드(기준 시각 고정)와 웹을 띄워 Playwright로 360px·1280px 스크린샷 13장을 찍고 직접 보며 고쳤다(`docs/design/screenshots/`, 점검표 `docs/design-review.md`).

### 2단계
- Flyway V2(테이블 14개), V3(시도 17개). 통합 테스트에서 MySQL 8.4에 적용 확인.
- 시트 가져오기 명령: 로컬 Compose DB에 실제로 실행해 분야 64, 공모전 12, 일정 24, 축제 14 확인. 다시 돌려도 그대로(`InitialDataImportIT`). 경고 13건(시군구 코드 없음 12, 선착순 1).
- 견본 200건 명령: local에서 200건, prod 환경 값으로는 거부되는 것을 실제 실행으로 확인.
- 로컬 기준 시각 고정: `APP_CLOCK_FIXED_INSTANT`로 `/api/v1/ping`이 2026-12-13T09:00+09:00을 돌려줌.
- 테스트: 단위 48, 통합 11 통과. ADR-0016.

### 1단계

- 0단계 문서 PR 1 합침.
- 백엔드 뼈대: `./gradlew build` 통과(단위 2, 통합 5. 통합은 Testcontainers MySQL 8.4·Redis 8).
- 웹 뼈대: `npm run lint && npm run typecheck && npm test && npm run build` 통과(테스트 3).
- 로컬 Compose: `docker compose up -d --wait` 세 서비스 healthy. 백엔드 `bootRun`이 붙어 `/actuator/health` UP, Flyway V1 적용, DB 시간대 +09:00·utf8mb4 확인. Vite 개발 서버 프록시로 `/api/v1/ping` 응답 확인. `/actuator/env` 404, 없는 API 주소는 `application/problem+json` 404.
- gitleaks: 로컬에서 기록 전체·작업 폴더 검사, 발견 없음.
- 결정 기록 ADR-0015(Spring Boot 4.1, Java 25, 정적 분석은 키 준비 후).

## 다음 세션의 첫 작업

- 관문 B 답을 받는다(화면 방향, 주 색상, 지도 시안). 고칠 것이 있으면 3단계 PR에서 고친다.
- 승인되면 3단계 PR을 합치고 4단계: 축제 API(지역별 수, 목록, 상세), 최신 경계 데이터(U15), 시군구 확대, 기간 선택, 공고 달력·지난 공모전(`/contests/calendar`, `/contests/past`).

## 미확인

- 시도 코드 중 강원·전북 외 15개는 행정표준코드 공식 파일과 대조 전(4단계).
- Spring Boot 4.1 지원 종료일은 제3자 정리 글 기준. 공식 지원 표 재확인 필요.
- 메일 무료 한도(공식), 카카오맵 한도, SGIS 경계 이용 조건, Sentry 무료 등급, 도메인·Play 등록비 금액.
- 만 14세 미만 관련 법령 원문, 이름 "열림표" 상표·도메인.
- 시트에 지난 회차 38건 탭이 없다.
- 지도 시안의 경계 데이터(2013 통계청, southkorea-maps 저장소 경유) 이용 조건. 시안 전용으로만 쓴다(`data/geo/README.md`).
- 글자 200% 확대 화면, 실제 휴대폰에서의 지도 성능은 아직 확인하지 않았다.

## 알려진 문제

- CI에 정적 분석(SonarCloud)·의존성 점검(Dependency-Check)이 아직 없다. 브리프 13절 요구. USER_TODO U14 키가 오면 추가(ADR-0015).
- 브리프 4.1절 축제 운영 시간·입장료는 공공데이터에 없다. 관리자 입력.
- `/contests/calendar`, `/contests/past`(CT-09, CT-13)와 소분류 필터 화면은 아직 없다(4단계 앞부분에 넣는다).
- 지도: 시도를 눌렀을 때 확대·시군구 경계, 기간 선택은 4단계. 대구·경북 경계는 군위군 편입 전 모양.
- 웹 CSS가 글꼴 정의 때문에 170KB(압축 63KB)다. 굵기 3가지만 남겨 줄인 값이고, 더 줄이려면 글꼴 서브셋을 직접 만들어야 한다.
- 로그인 필요 상태 화면은 5단계(로그인)와 함께 만든다.

## 사용 못 한 도구

- code-simplifier: 2단계는 새로 쓴 코드가 적고 리뷰(code-review)로 대신했다. 3단계 기능 구현 뒤에 돌린다.

- ghcr.io 이미지: 이 작업 환경에서 내려받기가 막혀 Docker Hub 이미지를 썼다.

## 사용자에게 필요한 것

- **관문 B 확인**(docs/reviews/gate-B-report.md).
- USER_TODO의 U15(지도 경계 데이터 키), U1(Oracle 서버), U7·U10(Play Console, 테스터 12명), U14(SonarCloud·NVD 키).
