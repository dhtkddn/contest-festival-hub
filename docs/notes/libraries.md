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

## QueryDSL (OpenFeign 포크)

- `querydsl-jpa`는 7.8.2가 있지만 `querydsl-apt`는 7.8까지만 올라와 있다(2026-12-13 Maven Central). apt는 `querydsl-apt:7.8:jpa` + `jakarta.persistence-api`를 annotationProcessor로.
- 패키지는 원본과 같다(`com.querydsl.jpa.impl.JPAQueryFactory`, `JPAExpressions`).
- `like(pattern, escape)`보다 `contains(text)`를 쓴다. `contains`는 QueryDSL이 `%`, `_`를 이스케이프해 준다(ContestQueryIT로 확인).
- 연관 관계 없는 엔티티끼리도 `.join(category).on(...)`, `.leftJoin(parent).on(...)`으로 묶을 수 있다(Hibernate 7).

## 시간대 (Hibernate + MySQL)

- `hibernate.jdbc.time_zone`을 켜 두면 JVM 시간대(서버는 UTC)와 달라질 때 `LocalTime`·`LocalDateTime` 값과 파라미터가 9시간 밀렸다(18:00 마감이 09:00으로 읽힘). 저장 값은 모두 한국 벽시계 시각이라 이 설정을 뺐다. 기준 시각은 `Clock`(Asia/Seoul)으로만 만든다.
- 통합 테스트 MySQL도 Compose처럼 `TZ=Asia/Seoul`로 띄운다(`CURRENT_TIMESTAMP` 기본값이 같아지도록).

## springdoc 3.3

- `springdoc.api-docs.enabled`, `springdoc.swagger-ui.enabled`로 끈다. 운영 기본값은 꺼짐(`API_DOCS_ENABLED`).
- `springdoc.model-converters.java-nullable-property-customizer.enabled=true`이면 JSpecify `@Nullable` 레코드 필드가 3.1 명세에서 `type: [x, "null"]`이 된다. required는 `OpenApiCustomizer`로 모든 속성에 붙였다.
- MockMvcTester `uri(String)`은 템플릿이라 `%25`를 다시 인코딩한다. `%`가 든 값은 `uri("...?q={q}", "100%")`로.

## React Router 8

- `react-router-dom` 패키지가 없어졌다. `react-router`에서 가져오고, `RouterProvider`는 `react-router/dom`.
- 데이터 모드: `createBrowserRouter(routes)`, 테스트는 `createMemoryRouter(routes, { initialEntries })`.

## 카카오맵 JavaScript SDK (4단계, 내 주변)

- 스크립트 `https://dapi.kakao.com/v2/maps/sdk.js?appkey=<JavaScript 키>&autoload=false`를 넣고 `kakao.maps.load(콜백)` 안에서 `new kakao.maps.Map(요소, { center: new kakao.maps.LatLng(위도, 경도), level })`. 마커는 `new kakao.maps.Marker({ position, map })`, 여러 점이 다 보이게는 `LatLngBounds.extend` 뒤 `map.setBounds`. (공식 문서 apis.map.kakao.com/web/documentation, Context7 2026-12-13)
- 키는 사이트 도메인을 등록해야 동작한다. 이 작업 환경에서는 키도 없고 dapi.kakao.com도 막혀 있어 **실제 지도는 띄워 보지 못했다**. 키가 없거나 실패하면 목록만 보여 주는 경로만 확인했다.

## mapshaper, topojson (지도 경로 만들기)

- `mapshaper -each '식' -dissolve2 필드 copy-fields=… -simplify 5% keep-shapes -clean -o format=topojson`: 속성 계산 → 합치기 → 단순화. 명령은 `data/geo/README.md`.
- `topojson-client`의 `merge(topology, geometries)`로 시군구를 시도 하나로 합친다(공유 경계가 사라짐). `import.meta.glob('./sigungu/*.json', { import: 'default' })`는 파일마다 따로 받는 묶음을 만든다.

## Spring Security 7 (5단계, 인증)

- 리소스 서버 JWT: `NimbusJwtDecoder.withSecretKey(key).macAlgorithm(MacAlgorithm.HS256).build()`, 발급은 `NimbusJwtEncoder.withSecretKey(key).build()` + `JwsHeader.with(MacAlgorithm.HS256)`. (Context7 `/websites/spring_io_spring-security_reference` 7.0, 2026-12-13)
- Boot 4 스타터 이름: `spring-boot-starter-security-oauth2-resource-server`, 테스트는 `spring-boot-starter-security-test`.
- `Argon2PasswordEncoder.defaultsForSpringSecurity_v5_8()`은 Bouncy Castle(`bcprov-jdk18on`)이 있어야 한다.
- 필터 단계의 401·403은 `@RestControllerAdvice`를 거치지 않는다. `authenticationEntryPoint`에서 직접 problem+json을 쓴다.
- `@WebMvcTest`는 기본 보안 설정이 걸려 401이 난다. 응답 내용만 보는 테스트는 `@AutoConfigureMockMvc(addFilters = false)`.
- 메일 스타터를 넣으면 메일 서버 상태가 `/actuator/health`에 들어간다. `management.health.mail.enabled=false`로 뺐다.

## 이 작업 환경에서 알게 된 것

- ghcr.io 이미지의 실제 파일 서버(pkg-containers.githubusercontent.com)는 이 클라우드 세션에서 막혀 있다. Docker Hub 이미지를 쓴다.

## Capacitor 9 (7단계, Android 앱)

- CLI(`@capacitor/cli` 9.2)는 Node 24 이상이 있어야 돈다. 웹만 빌드할 때는 Node 22로 된다. Android 쪽은 AGP 9.4, Gradle 9.8, JDK 21, minSdk 26. (Context7 `/ionic-team/capacitor-docs`, 2026-12-13)
- 설정 파일에서 `android.path`로 Android 프로젝트 위치를 바꿀 수 있다(`../mobile/android`).
- `plugins.CapacitorHttp.enabled = true`면 `fetch`·`XMLHttpRequest`가 기기의 HTTP로 나간다. `CapacitorCookies.enabled = true`면 `document.cookie`와 기기 쿠키 저장소가 이어진다. **기기에서 리프레시 쿠키가 실제로 유지되는지는 아직 못 봤다.**
- 푸시(`@capacitor/push-notifications`): `checkPermissions` → `requestPermissions` → `register()` → `registration` 이벤트의 `token.value`. 누름은 `pushNotificationActionPerformed`의 `notification.data`. `google-services.json`이 `mobile/android/app/`에 없으면 Gradle이 구글 서비스 플러그인을 붙이지 않고, 그 상태에서 `register()`를 부르면 실패한다.
- 뒤로 가기(`@capacitor/app`): `App.addListener('backButton', ({ canGoBack }) => …)`, 앱 내리기는 `App.minimizeApp()`.

## FCM HTTP v1 (7단계, 서버)

- 접근 토큰: 서비스 계정 키의 `client_email`·`private_key`로 RS256 JWT(`iss`, `scope=https://www.googleapis.com/auth/firebase.messaging`, `aud=token_uri`, `iat`, `exp` 1시간 이내)를 만들어 `token_uri`에 `grant_type=urn:ietf:params:oauth:grant-type:jwt-bearer`로 보낸다.
- 보내기: `POST https://fcm.googleapis.com/v1/projects/{project_id}/messages:send`, 본문 `{ "message": { "token", "notification": { "title", "body" }, "data": { … } } }`. `data` 값은 모두 문자열.
- 오류: 404 `UNREGISTERED`는 토큰 삭제, 400 `INVALID_ARGUMENT`는 내용 오류일 수 있어 삭제하지 않음, 429·5xx는 나중에 다시. (firebase.google.com/docs/cloud-messaging, 2026-12-13)
- 실제 FCM으로는 보내 보지 못했다(Firebase 프로젝트 없음, U8). 로컬 가짜 서버로 요청 모양과 오류 처리만 확인했다.

## k6 2.4 (8단계, 부하 시험)

- `options.scenarios`에 실행 방식(`ramping-vus` 등)과 `exec`(돌릴 함수 이름)를 적는다. 요청에 `tags`를 붙이면 `http_req_duration{kind:list}`처럼 꼬리표별 기준(`thresholds`)을 둘 수 있다. (Context7 `/grafana/k6-docs` v2.4, 2026-12-14)
- 기준을 넘으면 k6가 종료 코드 99로 끝난다. 스크립트에서 `set -e`를 쓰면 다음 시나리오가 돌지 않는다.
- `handleSummary(data)`가 돌려준 객체의 키가 파일 경로면 그 파일로 쓴다. p99는 기본 요약에 없어 `summaryTrendStats`에 넣어야 한다.
- 도커로 돌릴 때 `--network host`, 결과 파일을 쓰려면 `--user`로 현재 사용자를 준다.

## MySQL 실행 계획 (8단계)

- `EXPLAIN ANALYZE`는 실제로 돌려 본 시간과 행 수를 보여 준다. 어림(rows=)과 실제(actual rows=)가 크게 다르면 통계가 틀렸거나 인덱스 모양이 맞지 않는 것이다.
- 어떤 문장이 시간을 쓰는지는 `performance_schema.events_statements_summary_by_digest`(문장 모양별 횟수, 합계 시간, 읽은 행 수). 재기 전에 `TRUNCATE`로 비운다.
- 계산 열: `GENERATED ALWAYS AS (식) STORED`. 인덱스를 걸 수 있고 INSERT에서 값을 주지 않는다. JPA에서는 `@Column(insertable = false, updatable = false)`.

## Micrometer Prometheus, Sentry (9단계)

- `io.micrometer:micrometer-registry-prometheus`를 runtimeOnly로 넣고 `management.endpoints.web.exposure.include`에 `prometheus`를 더하면 `/actuator/prometheus`가 생긴다. p95를 Grafana에서 계산하려면 `management.metrics.distribution.percentiles-histogram.http.server.requests=true`(구간별 수 `_bucket`이 나온다).
- 수치 이름은 점이 밑줄로 바뀌고 계수기에는 `_total`이 붙는다: `contest.list.cache` → `contest_list_cache_total`. Hikari는 `hikaricp_connections_active` 등.
- Sentry: Spring Boot 4용은 `io.sentry:sentry-spring-boot-4-starter`(8.68.0 사용. 9.0은 아직 alpha). 자동 설정 전체가 `sentry.dsn`이 있을 때만 켜진다(Context7, sentry-java의 `SentryAutoConfiguration`). `sentry.send-default-pii=false`면 요청자 주소·쿠키·회원 정보를 보내지 않는다. 이 옵션은 다음 큰 버전(9)에서 `dataCollection`으로 바뀐다고 변경 기록에 있다(올릴 때 확인).
- 빈 DSN(`SENTRY_DSN=`)으로 앱이 뜨는 것은 확인했다. 실제 DSN으로 오류가 가는지는 확인하지 못했다.

## Nginx, certbot (9단계)

- nginx 이미지는 `/etc/nginx/templates/*.template`에서 **정의된 환경 변수만** 바꿔 `conf.d`에 쓴다. `$uri` 같은 nginx 변수는 그대로 남는다. 컨테이너가 만들어질 때만 하므로 reload로는 틀이 다시 읽히지 않는다.
- `add_header`는 안쪽 블록에 하나라도 있으면 바깥 것이 모두 사라진다. 캐시는 `expires`로 주었다.
- `ssl_reject_handshake on`(1.19.4 이상): 모르는 이름으로 온 TLS 연결을 인증서 없이 거절한다.
- upstream의 이름(`api-blue`)은 nginx가 뜨거나 reload 할 때 한 번 찾는다. 그 이름의 컨테이너가 없으면 뜨지 못한다.
- IPv6가 꺼진 기계에서는 `listen [::]:80`이 있으면 nginx가 뜨지 못한다.
- certbot의 `live/`, `archive/`는 root만 읽을 수 있게 만들어진다. 다른 계정에서 `[ -f live/…/fullchain.pem ]`은 거짓이 될 수 있다.
