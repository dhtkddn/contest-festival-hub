# 초기 데이터 시트 → 테이블 대응

원본: `data/initial/`. 규칙: 빈칸과 "미확인"은 NULL. 값을 지어내지 않는다. 대응이 안 되는 행은 가져오기 보고서에 남기고 건너뛴다.

## 공모전 (개발용) → contest 외

| 시트 열 | 테이블.열 | 변환 |
|---|---|---|
| 공모전 ID (K0001) | `contest.external_code` 대신 가져오기 매핑 파일에만 | 일정 탭과 잇는 데만 쓴다 |
| 공모전명 | contest.title | |
| 접수 시작 | contest.apply_start | 빈칸이면 NULL(등록 시점부터 접수 중, ADR-0002) |
| 접수 마감 / 마감 시각 | apply_end_date / apply_end_time | 시각 빈칸이면 NULL(23:59로 계산) |
| 신청 링크 / 링크 종류 / 링크 확인일 | contest_link(is_primary=true).url / kind / verified_on | 공식 신청→OFFICIAL_APPLY, 공식 홈페이지→OFFICIAL_HOME, 모음 사이트→AGGREGATOR, 정부 보도자료→PRESS |
| 보조 링크 | contest_link(is_primary=false) | 종류가 없어 OTHER. 관리자가 고친다 |
| 분야 1~3 | contest_category | 소분류 이름으로 매칭(12건 모두 일치 확인) |
| 초등·중등·고등·대학·일반 (O) | contest_target | O인 것만 행 생성 |
| 최소 나이 / 최대 나이 | age_min / age_max | |
| (참가 자격 원문, 비고의 출생 연도) | age_basis, birth_from, birth_to | 자동 추출하지 않는다. 관리자가 확인 후 입력 |
| 지역 제한 | contest_region_restriction + region_restriction_text | "부산·경남", "충북 충주"를 `·`와 공백으로 나눠 region 이름·줄임 이름으로 매칭. 원문은 text에 |
| 소속 제한 | affiliation_restricted, affiliation_text | 값 있으면 true |
| 참가 자격 (원문) | eligibility_raw | 시트 작성자가 요약한 글 |
| 참가 형태 | contest_participation | 개인→INDIVIDUAL, 팀→TEAM, 개인 또는 팀→둘 다, 단체 (개인 불가)→ORGANIZATION, "개인 (Track 01), 기관 (Track 02)"→INDIVIDUAL+ORGANIZATION, 미확인→행 없음 |
| 팀 최소·최대 인원 | team_min / team_max | |
| 선발 인원 | recruit_count | |
| 진행 방식 | progress_mode | 혼합→HYBRID, 작품 제출→SUBMISSION, 미확인→NULL |
| 접수 방법 | apply_method | 글 그대로 |
| 총상금 (만 원) | total_prize_krw | ×10,000 |
| 부가 혜택 | benefits | |
| 참가비 | entry_fee | |
| 주최 / 주관 | host_name / organizer_name | |
| 주최 유형 | contest_host_type | 정부→GOV, 기업→COMPANY, 대학→UNIVERSITY, 민간 단체→NONPROFIT, "정부·기업"→GOV+COMPANY |
| 비고 | internal_note | "주소 확인 필요" 같은 작업 메모라 공개하지 않는다 |
| (선착순) | first_come | 비고·자격 원문에 "선착순"이 있으면 가져오기 보고서에 표시만, 값은 관리자가 확인 |
| (출처) | source_url | 시트에 별도 열 없음. 신청 링크를 출처로 쓴다 |
| (최종 확인일) | last_verified_on | 링크 확인일 |

## 공모전 일정 → contest_schedule

| 시트 열 | 테이블.열 | 변환 |
|---|---|---|
| 공모전 ID | contest_id | 위 매핑으로 |
| 일정 종류 | kind + label | 접수→APPLY, 사전 설명회·오리엔테이션→BRIEFING, 예선*→PRELIM, 본선*→FINAL, 결과 발표→ANNOUNCE, 그 밖(사전 캠프, 후속 행사)→ETC. label에는 원래 이름 |
| 시작일 / 종료일 | start_date / end_date | |
| 시각 ("18:00 마감") | at_time | 앞의 시각만 |
| 방식 | method + method_text | 온라인→ONLINE, 오프라인→OFFLINE, 우편→POSTAL, "우편 + 이메일"→MIXED. 원문은 method_text |
| 장소 | place | |
| 비고 | memo | |

## 분야 분류 → category

대분류 9개를 parent 행으로, 소분류 55개를 자식으로. "이런 공모전이 해당"은 관리자 화면 도움말(`category.description`)로 쓴다. 분야 ID(C101)는 정렬 순서로 쓴다.

## 축제 목록 (예전 구조) → festival

개발용 14건. 운영에서는 공공데이터 가져오기로 대체한다.

| 시트 열 | 테이블.열 | 변환 |
|---|---|---|
| 축제명 | name | |
| 상태 (12/13 기준) | 버림 | 날짜로 계산한다(ADR-0002) |
| 시도 (서울, 충남) | sido_code | region.short_name으로 매칭 |
| 시군구 | sigungu_code | 빈칸 3건(여러 곳에서 열림)은 NULL |
| 장소 | place | |
| 시작일 / 종료일 | start_date / end_date | 종료일 빈칸 1건은 NULL |
| 비고 | note | "18~22시", "무료" 같은 운영 시간·입장료가 섞여 있다. 자동으로 나누지 않고 관리자가 opening_hours·fee로 옮긴다 |
| 출처 | source_url | |
| 축제 페이지 / 링크 종류 | festival_link | 문체부 축제 목록→GOV_LIST, 서울시·부산시 공식 안내→OFFICIAL, 한국관광공사→TOURISM_ORG, 모음 글→AGGREGATOR |
| (주소, 위도·경도) | 없음 | 시트에 없다. 이 14건은 "내 주변" 지도에 나오지 않는다 |
