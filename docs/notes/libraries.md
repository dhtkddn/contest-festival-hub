# 라이브러리 확인 메모

같은 내용을 다시 찾지 않도록, Context7·공식 문서에서 확인한 핵심만 적는다. 버전은 확인한 날 기준.

## 버전 (2026-12-13, Maven Central·npm)

| 영역 | 버전 |
|---|---|
| Java | 25 (LTS) |
| Spring Boot / Gradle | 4.1.3 / 9.9.4 |
| io.spring.dependency-management | 1.1.7 |
| QueryDSL (3단계) | io.github.openfeign.querydsl 7.8.2 |
| springdoc-openapi (3단계) | 3.3.0 |
| ShedLock (6단계) | 7.12.0 |
| MySQL / Redis 이미지 | mysql:8.4 / redis:8 |
| Node | 22 LTS |
| Vite / React / TypeScript | 8.4 / 19.3 / 7.0 (Vite 템플릿 기본) |
| React Router / TanStack Query / Vitest | 8.5 / 5.108 / 5.1 |
| 린트 | oxlint (Vite 템플릿 기본) |
| GitHub Actions | checkout v7, setup-java v6, setup-node v7, gradle/actions v6 |
| gitleaks | zricethezav/gitleaks:v8.30.1 |

## Spring Boot 4에서 바뀐 것 (3.x 예제를 그대로 쓰지 말 것)

- 웹 스타터는 `spring-boot-starter-webmvc` (`-web`은 사용 중단 예정). 테스트는 `spring-boot-starter-webmvc-test`.
- Flyway는 `spring-boot-starter-flyway`가 있어야 자동 설정된다. MySQL은 `flyway-mysql` 추가.
- `@WebMvcTest`, `@AutoConfigureMockMvc` 패키지: `org.springframework.boot.webmvc.test.autoconfigure`.
- AssertJ가 있으면 `MockMvcTester`가 자동 등록된다. `bodyJson().extractingPath("$.x")`로 JSON 검증.
- Testcontainers 2.x: 모듈 이름 `testcontainers-mysql`, `testcontainers-junit-jupiter`. 클래스 `org.testcontainers.mysql.MySQLContainer`(제네릭 없음). `@ServiceConnection(name = "redis")`로 GenericContainer 연결.
- `spring.mvc.problemdetails.enabled=true` + `ResponseEntityExceptionHandler` 상속으로 404 등도 `application/problem+json`.

## React Router 8

- `react-router-dom` 패키지가 없어졌다. `react-router`에서 가져오고, `RouterProvider`는 `react-router/dom`.
- 데이터 모드: `createBrowserRouter(routes)`, 테스트는 `createMemoryRouter(routes, { initialEntries })`.

## 이 작업 환경에서 알게 된 것

- ghcr.io 이미지의 실제 파일 서버(pkg-containers.githubusercontent.com)는 이 클라우드 세션에서 막혀 있다. Docker Hub 이미지를 쓴다.
