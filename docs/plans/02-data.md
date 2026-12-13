# 2단계 데이터 실행 계획

**목표:** 시트의 공모전 12건, 일정 24건, 분야 64개(대 9 + 소 55), 축제 14건과 견본 200건이 로컬 DB에 들어간다(브리프 15절 2단계 완료 조건).

**구조:** Flyway V2가 공모전·축제·지역·분야 테이블을 만든다(회원 쪽 테이블은 쓰는 단계인 5단계에서 추가). 가져오기와 견본 생성은 같은 Spring Boot 앱을 "명령 모드"로 실행한다(`--app.command=import-initial` 등). 웹 서버를 띄우지 않고 일을 마치면 종료한다. 쓰기는 `JdbcClient`로 한다(엔티티는 3단계 조회 API에서 만든다).

**명세:** `docs/erd.md`, `docs/data-mapping.md`, ADR-0002, ADR-0009, ADR-0013, 브리프 5.1·5.1.1·5.3절.

## 전역 제약

- 빈칸과 "미확인"은 NULL. 값을 지어내지 않는다.
- 견본 데이터는 이름에 "[견본]", `is_sample = true`. prod 환경에서는 생성 명령이 실행을 거부한다.
- 가져오기는 여러 번 돌려도 중복이 생기지 않는다(멱등).
- 시도 코드는 행정표준코드(법정동 시도 2자리). 강원특별자치도 51, 전북특별자치도 52(KOSIS 확인). 시군구 전체 목록은 4단계에서 공식 파일로 넣는다.

## 검토 초점

1. "미확인", 빈칸, 공백만 있는 칸 → NULL (`SheetValuesTest`)
2. "개인 (Track 01), 기관 (Track 02)", "정부·기업" 같은 여러 값 칸 (`ContestRowMapperTest`)
3. 지역 제한의 시군구를 아직 모를 때: 시도 단위로 넣고 경고를 남긴다(넓게 제한되는 쪽이 안전) (`ContestRowMapperTest`)
4. 두 번 실행해도 건수가 같다 (`InitialDataImportIT`)
5. prod 프로필에서 견본 생성 거부, 로컬 고정 시계가 prod에서 무시되지 않고 거부된다 (`SampleGuardTest`, `TimeConfigTest`)

### 작업 1: 스키마 V2 + 지역·시도 기준 데이터
- `db/migration/V2__contest_festival_schema.sql`, `V3__seed_sido.sql`
- 확인: `ApplicationIT`가 V2·V3 적용 후에도 뜬다, `ddl-auto: validate` 유지

### 작업 2: 시트 읽기와 변환 (단위 테스트)
- `importer/sheet/SheetValues`(NULL 규칙, 날짜·시각·정수 변환), `ContestRowMapper`, `ScheduleRowMapper`, `FestivalRowMapper`, `RegionMatcher`
- 테스트: 위 검토 초점 1~3, 일정 종류 표(접수→APPLY …), 방식 표(우편 + 이메일→MIXED), "18:00 마감"→18:00, 총상금 ×10,000

### 작업 3: 가져오기 명령 (통합 테스트)
- `importer/InitialDataImporter`, `command/CommandRunner`(`app.command`), 결과 보고서(건수, 경고 목록)를 로그와 `build/import-report.txt`로
- `InitialDataImportIT`: 12·24·64·14 건, 두 번 실행해도 같음, K0008 지역 제한 2행(부산, 경남)

### 작업 4: 견본 200건
- `sample/SampleContestGenerator(Clock, Random seed)`: 학교급·분야·주최 유형·지역 제한·마감일(오늘-10일 ~ +90일) 조합. 마감 지난 것 일부 포함(지난 공모전 화면용)
- `SampleGuard`: `app.environment=prod`면 예외
- 테스트: 200건, 전부 "[견본]"으로 시작, 같은 seed면 같은 결과, prod 거부

### 작업 5: 로컬 기준 시각 고정
- `app.clock.fixed-instant`(예: 2026-12-13T09:00:00+09:00). `app.environment`가 local이 아닐 때 설정돼 있으면 앱이 시작을 거부
- 테스트: `TimeConfigTest` 추가 2건

### 작업 6: 문서
- `CLAUDE.md` 명령, `docs/study/02-data.md`, `docs/STATUS.md`, 필요한 ADR
