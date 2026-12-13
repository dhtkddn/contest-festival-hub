# 초기 데이터

사용자가 2026-12-13에 준 "공모전·축제 초기 데이터" 원본. 수정하지 않는다. 가져오기 명령(2단계)이 이 파일을 읽는다.

| 파일 | 시트 탭 | 행 |
|---|---|---|
| contests.csv | 공모전 (개발용) | 12 |
| contest_schedules.csv | 공모전 일정 | 24 |
| categories.csv | 분야 분류 | 대분류 9, 소분류 55 |
| festivals.csv | 축제 목록 (예전 구조) | 14 |
| initial-data.xlsx | 위 네 탭 | |

열별 대응은 `docs/data-mapping.md`. 빈칸과 "미확인"은 모른다는 뜻이라 NULL로 넣는다.
