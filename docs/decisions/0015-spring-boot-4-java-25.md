# ADR-0015 Spring Boot 3 대신 Spring Boot 4.1, Java 25를 쓴다

- 상태: 채택 (1단계, 2026-12-13)
- 문제: 브리프 6절은 "Spring Boot 3"이라고 적었지만, 같은 절에서 "작업 시점의 안정판(LTS 우선)을 공식 문서에서 확인하고 고르라"고 한다.
- 확인한 사실(2026-12-13): Maven Central 최신은 Spring Boot 4.2.0, 4.1.3. Spring Boot 3.5(3.x 마지막)는 2026년 6월에 무료 지원이 끝났고, 4.0은 2026-12-31에 끝난다. 4.1은 2027년 7월까지 지원된다는 자료가 있다(제3자 정리 글, 공식 지원 표 재확인 필요).
- 선택지: (1) 3.5.x — 보안 패치가 더 나오지 않는다 (2) 4.2.0 — 가장 새롭지만 나온 지 얼마 안 돼 주변 라이브러리(QueryDSL, springdoc) 호환 확인이 덜 됐다 (3) 4.1.3 — 패치가 3번 나온 안정판
- 선택: (3) Spring Boot 4.1.3, Java 25(현재 최신 LTS), Gradle 9.9.4
- 이유: 지원이 끝난 버전으로 새 프로젝트를 시작하면 면접에서 그 이유를 설명하기 어렵다. 4.1은 출시 기간(12주) 내내 지원된다. 4.2로는 4.2.1 이후 패치가 쌓이면 올린다(백로그).
- 감수한 단점: 인터넷의 Spring Boot 예제 상당수가 3.x 기준이라 그대로 쓰면 안 된다. 4.x에서 바뀐 것: 스타터 이름(`spring-boot-starter-webmvc`, `spring-boot-starter-flyway`), 테스트 애너테이션 패키지(`org.springframework.boot.webmvc.test.autoconfigure`), Testcontainers 2.x 패키지(`org.testcontainers.mysql.MySQLContainer`). `docs/notes/libraries.md`에 적어 둔다.
- 함께 정한 것: QueryDSL은 관리가 사실상 멈춘 `com.querydsl`(5.1.0) 대신 관리되는 OpenFeign 포크(`io.github.openfeign.querydsl`)를 3단계에서 쓴다.

# 함께 기록: CI의 정적 분석과 의존성 점검은 11단계에

- 브리프 13절은 PR마다 정적 분석(SonarQube/SonarCloud)과 의존성 점검(OWASP Dependency-Check)을 요구한다.
- 1단계 CI에는 빌드, 단위·통합 테스트, 비밀 값 검사(gitleaks)만 넣었다. SonarCloud는 사용자 계정 연결과 토큰이, Dependency-Check는 NVD API 키가 있어야 제대로 돈다(USER_TODO U14). 키가 준비되면 바로 추가하고, 늦어도 11단계 완료 조건에 넣는다.
- gitleaks는 GitHub Action 대신 Docker Hub의 공식 이미지(`zricethezav/gitleaks`)를 직접 돌린다. 액션은 조직 계정에서 라이선스가 필요할 수 있고, 이미지 실행이 로컬과 CI에서 같은 명령이다.
