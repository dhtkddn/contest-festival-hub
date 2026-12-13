# 2단계 학습 문서: 데이터

## 만든 것

- Flyway V2: 공모전·축제·지역·분야 테이블 14개. V3: 시도 17개.
- 시트 가져오기 명령: 공모전 12, 일정 24, 분야 64(대 9 + 소 55), 축제 14건을 넣는다. 두 번 돌려도 그대로.
- 견본 공모전 200건 생성 명령: "[견본]" 표시, 같은 seed면 같은 데이터, prod에서 거부.
- 로컬 기준 시각 고정: `APP_CLOCK_FIXED_INSTANT`(local에서만).

## 핵심 결정

1. **가져오기를 같은 앱의 명령 모드로** (ADR-0016): 스키마·규칙을 한 곳에서 관리.
2. **멱등 가져오기**: `import_key` 유일 키로 이미 있는 건 건너뛴다.
   - 용어: *멱등* = 여러 번 실행해도 한 번 실행한 것과 결과가 같은 성질.
3. **시트 값은 대응표로만 변환**: 키워드 추측은 "단체 (개인 불가)" 같은 값에서 틀린다. 모르는 값은 비우고 경고.
4. **환경 값이 없으면 prod로 본다**: 견본 데이터가 실수로 운영에 들어가는 길을 막는다.
5. **견본 데이터에 경계 사례를 일부러 넣음**: 어제 마감, 오늘 마감, 접수 예정이 반드시 들어간다. 화면의 "오늘 마감", "지난 공모전"을 항상 확인할 수 있다.

## 버린 대안

- Python 스크립트로 CSV → SQL: 빠르지만 규칙이 Java와 둘로 갈라진다.
- 가져올 때 "선착순"을 자동으로 켜기: 문맥에 따라 틀릴 수 있어 보고서에 표시만 하고 사람이 켠다.

## 면접 예상 질문

1. **초기 데이터를 어떻게 넣었나요?** 같은 앱의 명령 모드로, 한 트랜잭션에 넣고 유일 키로 중복을 막았다. 통합 테스트가 건수와 두 번 실행을 확인한다.
2. **견본 데이터가 운영에 섞이지 않게 어떻게 했나요?** `is_sample` 표시, 이름의 "[견본]", 환경 값이 prod(기본값)이면 생성 명령이 예외로 멈춘다. 테스트로 확인.
3. **시트에 "미확인"이 많은데 어떻게 처리했나요?** 모르는 값은 NULL. 화면에서 "주최 측 공지를 확인하세요"로 보여 준다(3단계). 지어내지 않는 것이 원칙.
4. **여러 값이 들어간 칸("정부·기업")은?** 다대다 테이블로 나눴다(ADR-0013). 필터에서 쓸 수 있게.
5. **날짜 관련 화면을 어떻게 확인하나요?** 시계를 주입받으므로 로컬에서 기준 시각을 고정할 수 있다. 운영에서는 설정돼 있으면 앱이 시작을 거부한다.

## 직접 읽어 볼 파일

1. `backend/src/main/resources/db/migration/V2__contest_festival_schema.sql`
2. `backend/src/main/java/kr/yeollimpyo/importer/sheet/ContestRowMapper.java`
3. `backend/src/main/java/kr/yeollimpyo/importer/InitialDataImporter.java`
4. `backend/src/main/java/kr/yeollimpyo/sample/SampleContestGenerator.java`
5. `backend/src/test/java/kr/yeollimpyo/importer/InitialDataImportIT.java`
