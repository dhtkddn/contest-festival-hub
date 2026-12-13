# 1단계 학습 문서: 저장소 뼈대

## 만든 것

- `backend/`: Spring Boot 4.1 + Java 25. 상태 확인(`/actuator/health`), 연결 확인(`/api/v1/ping`), 모든 오류를 같은 모양으로 내는 처리기, 한국 시간 `Clock`, Flyway 기준 마이그레이션.
- `frontend/`: Vite + React + TypeScript. 하단 탭 4개, 없는 주소 안내 화면.
- `deploy/compose/`: 로컬용 MySQL 8.4, Redis 8, Mailpit(가짜 메일함).
- `.github/workflows/ci.yml`: PR마다 백엔드 빌드·테스트, 웹 린트·타입·테스트·빌드, 비밀 값 검사.

## 핵심 결정

1. **Spring Boot 4.1** (ADR-0015): 3.x는 무료 지원이 끝났다. 지원 중인 가장 안정된 버전을 골랐다.
2. **시간을 `Clock` 빈으로 주입**: `LocalDate.now()`를 코드 곳곳에서 부르면 테스트에서 "마감 당일"을 만들 수 없다. 테스트는 고정 시계를 끼운다. CI 서버는 UTC라서 단위 테스트를 일부러 UTC로 돌려 한국 시간이 지켜지는지 확인한다.
3. **오류 응답 하나로 통일 (RFC 9457 Problem Details)**: 웹·앱이 오류를 한 가지 방식으로 처리한다. 예상 못 한 오류는 내부 내용을 숨긴다(보안).
   - 용어: *Problem Details* = 오류를 `type, title, status, detail` 필드를 가진 JSON으로 주자는 인터넷 표준.
4. **단위 테스트와 통합 테스트 분리**: 단위(`test`)는 몇 초, 통합(`integrationTest`, 파일 이름 `*IT`)은 Docker로 진짜 MySQL·Redis를 띄워 확인한다. CI는 둘 다 돈다.
   - 용어: *Testcontainers* = 테스트할 때 Docker 컨테이너로 진짜 DB를 잠깐 띄웠다 지우는 도구.
5. **로컬 포트는 127.0.0.1에만**: 카페 와이파이 같은 곳에서 남이 내 DB에 붙지 못하게.

## 버린 대안

- H2 같은 메모리 DB로 테스트: 빠르지만 MySQL과 문법·동작이 달라 "테스트는 통과했는데 운영에서 깨지는" 일이 생긴다.
- gitleaks GitHub Action: 조직 계정 라이선스 문제가 있을 수 있어 같은 도구의 Docker 이미지를 직접 실행.

## 면접 예상 질문

1. **왜 Spring Boot 3이 아니라 4인가요?** 3.5의 무료 지원이 2026년 6월에 끝났다. 새 프로젝트를 지원 끝난 버전으로 시작할 이유가 없었다. 바뀐 스타터·패키지 이름은 메모로 남겼다.
2. **시간 관련 버그를 어떻게 막나요?** 모든 날짜 계산은 주입한 `Clock`으로 하고 시간대를 Asia/Seoul로 못 박았다. JVM, DB 연결, Jackson, MySQL 서버 시간대를 모두 맞췄고, UTC 환경에서 테스트를 돌려 확인한다.
3. **통합 테스트에 왜 Testcontainers를 썼나요?** 운영과 같은 MySQL 8.4에서 마이그레이션과 쿼리를 확인하려고. 메모리 DB는 문법이 달라 놓치는 버그가 있다.
4. **CI에서 무엇을 막나요?** 빌드 실패, 테스트 실패, 비밀 값 커밋. 정적 분석과 의존성 점검은 키가 준비되면 추가한다(ADR-0015).
5. **Actuator를 왜 health만 열었나요?** `env`, `beans` 같은 엔드포인트는 설정 값과 내부 구조를 드러낸다. 테스트로 닫혀 있음을 확인한다.

## 직접 읽어 볼 파일

1. `backend/build.gradle.kts`
2. `backend/src/main/java/kr/yeollimpyo/common/time/TimeConfig.java`
3. `backend/src/main/java/kr/yeollimpyo/common/error/GlobalExceptionHandler.java`
4. `backend/src/test/java/kr/yeollimpyo/ApplicationIT.java`
5. `.github/workflows/ci.yml`
