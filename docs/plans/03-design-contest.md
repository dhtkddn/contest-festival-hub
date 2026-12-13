# 3단계 디자인과 공모전 조회 실행 계획

**목표:** 핵심 화면 4개(홈, 공모전 목록, 공모전 상세, 축제 전국 지도 시안)가 실제 데이터 12건 + 견본 200건으로 동작하고, 360px·1280px 스크린샷이 디자인 점검(브리프 9.2·9.3)을 통과한다 → 관문 B.

**명세:** 브리프 4.1(공모전), 4.5, 7.2·7.3, 9절, ADR-0002·0003, `docs/api.md`, `docs/screens.md` S01·S02·S03·S05.

## 전역 제약

- 상태·D-day 계산은 서버 도메인(`ContestPeriod`) 한 곳. 웹이 직접 계산해야 할 때는 같은 경계 사례 표(`shared/contest-period-cases.json`)로 Java·Vitest가 함께 검증.
- 목록은 커서 방식(`cursor`, `size` 기본 20, 최대 50). 엔티티를 응답으로 내보내지 않는다. N+1 금지(목록 쿼리 수를 테스트로 고정).
- 필터 상태는 URL에. 모르는 값은 "주최 측 공지를 확인하세요".
- 디자인: 9.2 금지 목록, Pretendard 하나, 글자 크기 5단계·굵기 3단계 이내, 4px 간격, 주 색상 하나 + 회색, 터치 영역 44px, 해요체, 라이트 모드만.

## 검토 초점

1. 마감 당일 23:59 전후, 마감 시각 18:00인 날 18:00 전후, 시작일 없음 → 상태·D-day (공용 표)
2. 커서가 같은 마감일 여러 건 사이에서 끊겨도 중복·누락 없음 (`ContestQueryIT`)
3. 필터 조합(학교급+분야+지역 제한 없음) 결과가 SQL과 같음, 숨김·견본 표시 규칙
4. 잘못된 커서·size·필터 값 → 400 Problem Details
5. 웹: 결과 0건, 불러오는 중, 오류 상태 화면

## 작업

1. `ContestPeriod` + 공용 경계 사례 표 (Java 단위 테스트, Vitest)
2. JPA 엔티티(조회용) + QueryDSL(OpenFeign 7.8.2) 목록 쿼리, 커서 인코딩, 상세, 분야 API, springdoc. 통합 테스트
3. 웹 타입 생성(openapi-typescript), API 클라이언트, TanStack Query 훅
4. 디자인 토큰(주 색상 결정 ADR), 기본 컴포넌트(Button, Chip, Badge(D-day), Card, Sheet, Skeleton, EmptyState, ErrorState)
5. 화면: 홈, 공모전 목록(필터 시트/사이드, 칩, 정렬, 검색, 결과 수, 무한 스크롤), 상세(일정표, 자격, 링크 종류)
6. 축제 전국 지도 시안(SVG + CSS, 시도 17개, 정적 숫자) — 경계 데이터 출처·이용 조건 확인
7. Playwright 스크린샷 360/1280, `docs/design-review.md`, 관문 B 보고
