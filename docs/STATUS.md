# 현재 상태

- 현재 단계: **2단계(데이터) 완료, PR CI 확인 중** → 다음은 3단계(디자인, 공모전 조회, 관문 B)
- 진행률: 2/12단계. 관문 A 통과(ADR-0014), 서비스 이름 열림표
- 마지막 갱신: 2026-12-13

## 이번 세션에서 끝낸 것 (확인한 방법)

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

- PR 3의 CI가 초록이면 합치기.
- 3단계: `docs/plans/03-design-contest.md` → 디자인 토큰(주 색상 선택과 이유), 기본 컴포넌트, 공모전 조회 API(QueryDSL 목록·필터·커서, 상세, 상태 계산 `ContestPeriod`), 핵심 화면 4개, 360px·1280px 스크린샷과 자체 점검 → **관문 B**.

## 미확인

- 시도 코드 중 강원·전북 외 15개는 행정표준코드 공식 파일과 대조 전(4단계).
- Spring Boot 4.1 지원 종료일은 제3자 정리 글 기준. 공식 지원 표 재확인 필요.
- 메일 무료 한도(공식), 카카오맵 한도, SGIS 경계 이용 조건, Sentry 무료 등급, 도메인·Play 등록비 금액.
- 만 14세 미만 관련 법령 원문, 이름 "열림표" 상표·도메인.
- 시트에 지난 회차 38건 탭이 없다.

## 알려진 문제

- CI에 정적 분석(SonarCloud)·의존성 점검(Dependency-Check)이 아직 없다. 브리프 13절 요구. USER_TODO U14 키가 오면 추가(ADR-0015).
- 브리프 4.1절 축제 운영 시간·입장료는 공공데이터에 없다. 관리자 입력.
- 웹 favicon은 Vite 기본 그림이다. 3단계 글자 로고 때 바꾼다.

## 사용 못 한 도구

- code-simplifier: 2단계는 새로 쓴 코드가 적고 리뷰(code-review)로 대신했다. 3단계 기능 구현 뒤에 돌린다.

- playwright(브라우저 조작): 1단계에는 화면이 없어 쓰지 않았다. 3단계에서 확인.
- ghcr.io 이미지: 이 작업 환경에서 내려받기가 막혀 Docker Hub 이미지를 썼다.

## 사용자에게 필요한 것

- USER_TODO의 U1(Oracle 서버), U7·U10(Play Console, 테스터 12명), U14(SonarCloud·NVD 키).
