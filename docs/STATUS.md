# 현재 상태

- 현재 단계: **1단계(저장소 뼈대) 완료, CI 확인 중** → 다음은 2단계(데이터)
- 진행률: 1/12단계. 관문 A 통과(ADR-0014), 서비스 이름 열림표
- 마지막 갱신: 2026-12-13

## 이번 세션에서 끝낸 것 (확인한 방법)

- 0단계 문서 PR 1 합침.
- 백엔드 뼈대: `./gradlew build` 통과(단위 2, 통합 5. 통합은 Testcontainers MySQL 8.4·Redis 8).
- 웹 뼈대: `npm run lint && npm run typecheck && npm test && npm run build` 통과(테스트 3).
- 로컬 Compose: `docker compose up -d --wait` 세 서비스 healthy. 백엔드 `bootRun`이 붙어 `/actuator/health` UP, Flyway V1 적용, DB 시간대 +09:00·utf8mb4 확인. Vite 개발 서버 프록시로 `/api/v1/ping` 응답 확인. `/actuator/env` 404, 없는 API 주소는 `application/problem+json` 404.
- gitleaks: 로컬에서 기록 전체·작업 폴더 검사, 발견 없음.
- 결정 기록 ADR-0015(Spring Boot 4.1, Java 25, 정적 분석은 키 준비 후).

## 다음 세션의 첫 작업

- PR 2의 CI가 초록이면 합치기.
- 2단계: `docs/plans/02-data.md` 작성 → Flyway V2 스키마(`docs/erd.md`), 시트 가져오기 명령(`docs/data-mapping.md`), 분야 분류, 견본 200건 생성(prod 거부 장치), 로컬 기준 시각 고정 설정(ADR-0013).

## 미확인

- GitHub Actions에서의 실제 통과(이 문서 작성 시점에 PR 2 CI 대기).
- Spring Boot 4.1 지원 종료일은 제3자 정리 글 기준. 공식 지원 표 재확인 필요.
- 메일 무료 한도(공식), 카카오맵 한도, SGIS 경계 이용 조건, Sentry 무료 등급, 도메인·Play 등록비 금액.
- 만 14세 미만 관련 법령 원문, 이름 "열림표" 상표·도메인.
- 시트에 지난 회차 38건 탭이 없다.

## 알려진 문제

- CI에 정적 분석(SonarCloud)·의존성 점검(Dependency-Check)이 아직 없다. 브리프 13절 요구. USER_TODO U14 키가 오면 추가(ADR-0015).
- 브리프 4.1절 축제 운영 시간·입장료는 공공데이터에 없다. 관리자 입력.
- 웹 favicon은 Vite 기본 그림이다. 3단계 글자 로고 때 바꾼다.

## 사용 못 한 도구

- playwright(브라우저 조작): 1단계에는 화면이 없어 쓰지 않았다. 3단계에서 확인.
- ghcr.io 이미지: 이 작업 환경에서 내려받기가 막혀 Docker Hub 이미지를 썼다.

## 사용자에게 필요한 것

- USER_TODO의 U1(Oracle 서버), U7·U10(Play Console, 테스터 12명), U14(SonarCloud·NVD 키).
