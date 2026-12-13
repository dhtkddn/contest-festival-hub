# ERD

기준: `PROJECT_BRIEF.md` 5.2절. 이유는 ADR-0001(대회·회차 분리), ADR-0002(상태 계산), ADR-0009(지역 코드).
초기 데이터 스프레드시트(`data/initial/`)와 2026-12-13에 대조했다. 열별 대응은 `docs/data-mapping.md`, 대조하며 바꾼 것은 ADR-0013.

공통 규칙
- 모든 테이블에 `created_at`, `updated_at` (DATETIME, KST 저장). 콘텐츠 테이블(contest, contest_series, festival)은 `created_by`, `updated_by`, `hidden_at`(소프트 삭제). 다이어그램에서는 줄이려고 생략했다. 수정 전후 값은 `admin_audit_log.diff`에 남는다.
- 모르는 값은 NULL. 지어내지 않는다.
- 회원 탈퇴는 `member` 행과 개인 정보 행을 실제로 지운다. 통계용 이벤트는 회원 번호 없이 남는다.

```mermaid
erDiagram
    contest_series ||--o{ contest : "회차"
    contest ||--o{ contest_schedule : "일정"
    contest ||--o{ contest_category : ""
    category ||--o{ contest_category : ""
    category ||--o{ category : "대분류-소분류"
    contest ||--o{ contest_target : "참가 대상"
    contest ||--o{ contest_participation : "참가 형태"
    contest ||--o{ contest_host_type : "주최 유형"
    contest ||--o{ contest_link : "링크"
    festival ||--o{ festival_link : "링크"
    region ||--o{ region : "시도-시군구"
    region ||--o{ festival : "시군구"
    member ||--|| member_preference : ""
    member ||--o{ member_interest_category : ""
    member ||--o{ member_interest_region : ""
    member ||--o{ bookmark : ""
    member ||--|| notification_setting : ""
    member ||--o{ device_token : ""
    member ||--o{ notification_log : ""
    contest ||--o{ bookmark : ""
    festival ||--o{ bookmark : ""
    contest ||--o{ recruit_post : "R2"
    member ||--o{ recruit_post : "R2"
    recruit_post ||--o{ abuse_report : "R2"
    correction_report }o--|| contest : "target_type=CONTEST"
    contest ||--o{ contest_region_restriction : "지역 제한"
    region ||--o{ contest_region_restriction : ""
    region ||--o{ region_boundary_map : ""
    member ||--o{ contest_suggestion : "R2"
    admin_user ||--o{ admin_audit_log : ""

    contest_series {
        bigint id PK
        varchar name "매년 열리는 대회 이름"
        varchar host_name
        varchar host_type "GOV, PUBLIC, COMPANY, UNIVERSITY, NONPROFIT"
    }
    contest {
        bigint id PK
        bigint series_id FK "nullable"
        varchar title
        int round_no "nullable, 회차"
        varchar host_name "주최(여러 곳이면 쉼표)"
        varchar organizer_name "nullable, 주관"
        int team_min "nullable"
        int team_max "nullable"
        int recruit_count "nullable, 선발 인원"
        varchar progress_mode "nullable, ONLINE, OFFLINE, HYBRID, SUBMISSION"
        datetime apply_start "nullable, 없으면 등록 시점부터 접수 중"
        date apply_end_date
        time apply_end_time "nullable, 없으면 23:59"
        datetime apply_closes_at "계산 열: 접수가 끝나는 시각(V9)"
        boolean first_come "선착순 마감 가능"
        int age_min "nullable"
        int age_max "nullable"
        varchar age_basis "nullable, MAN_AGE(만 나이), YEAR_AGE(연 나이)"
        date birth_from "nullable, 출생일 범위가 공지된 경우"
        date birth_to "nullable"
        varchar region_restriction_text "nullable, 원문 표현"
        boolean affiliation_restricted
        varchar affiliation_text "nullable"
        text eligibility_raw "원문 요약(직접 작성), 본문 복사 금지"
        bigint total_prize_krw "nullable"
        varchar benefits "nullable"
        varchar apply_method "nullable, 글"
        varchar entry_fee "nullable, 참가비 글"
        varchar internal_note "nullable, 관리자만 보는 비고"
        varchar source_url
        date last_verified_on
        datetime hidden_at "nullable"
        boolean is_sample "견본 데이터 표시, 운영 금지"
    }
    contest_region_restriction {
        bigint contest_id PK
        varchar region_code PK "시도 또는 시군구. 행이 없으면 지역 제한 없음"
    }
    region_boundary_map {
        varchar region_code PK
        varchar boundary_code "경계 데이터(SGIS 등) 코드"
        varchar boundary_source
    }
    contest_suggestion {
        bigint id PK
        bigint member_id FK "탈퇴 시 null"
        varchar title
        varchar host_name
        varchar official_url
        date apply_end_date "nullable"
        varchar status "CHECKED, PLANNED, DONE, REJECTED"
        bigint created_contest_id "nullable, 승인 후"
    }
    contest_participation {
        bigint contest_id PK
        varchar type PK "INDIVIDUAL, TEAM, ORGANIZATION. 행 없으면 미확인"
    }
    contest_host_type {
        bigint contest_id PK
        varchar host_type PK "GOV, PUBLIC, COMPANY, UNIVERSITY, NONPROFIT"
    }
    contest_schedule {
        bigint id PK
        bigint contest_id FK
        varchar kind "APPLY, BRIEFING, PRELIM, FINAL, ANNOUNCE, ETC"
        varchar label "화면 표시 이름(예: 본선 (해커톤), 사전 캠프)"
        date start_date "nullable"
        date end_date "nullable"
        time at_time "nullable"
        varchar method "nullable, ONLINE, OFFLINE, POSTAL, MIXED"
        varchar method_text "nullable, 원래 표현(예: 우편 + 이메일)"
        varchar place "nullable"
        varchar memo "nullable"
    }
    category {
        bigint id PK
        bigint parent_id FK "nullable, 대분류면 null"
        varchar name
        int sort_order
    }
    contest_category {
        bigint contest_id PK
        bigint category_id PK
    }
    contest_target {
        bigint contest_id PK
        varchar school_level PK "ELEMENTARY, MIDDLE, HIGH, UNIVERSITY, GENERAL"
    }
    contest_link {
        bigint id PK
        bigint contest_id FK
        varchar url
        varchar kind "OFFICIAL_APPLY, OFFICIAL_NOTICE, OFFICIAL_HOME, AGGREGATOR, PRESS, OTHER"
        boolean is_primary "신청하러 가기 버튼에 쓸 링크"
        date verified_on "nullable, 사람이 확인한 날"
        datetime last_checked_at "nullable"
        int last_status "nullable"
        int fail_count
    }
    region {
        varchar code PK "행정표준코드(법정동 시도 2자리, 시군구 5자리)"
        varchar parent_code FK "nullable"
        varchar name "현재 이름"
        varchar short_name "nullable, 줄임 이름(서울, 충남)"
        varchar level "SIDO, SIGUNGU"
        varchar former_names "변경 전 이름들, 가져오기 매칭용"
    }
    festival {
        bigint id PK
        varchar name
        varchar sido_code FK
        varchar sigungu_code FK "nullable"
        varchar place "nullable"
        varchar road_address "nullable"
        varchar jibun_address "nullable"
        decimal latitude "nullable"
        decimal longitude "nullable"
        date start_date
        date end_date "nullable, 시트에 종료일 없는 행 있음"
        varchar opening_hours "nullable"
        varchar fee "nullable"
        varchar contact "nullable"
        varchar organizer "nullable, 주관·주최"
        varchar note "nullable, 비고(행사 설명이 아닌 사실 메모)"
        varchar source "PUBLIC_DATA, ADMIN"
        varchar source_url "출처 주소"
        varchar source_key "공공데이터 중복 방지 키"
        date last_verified_on
        datetime hidden_at "nullable"
        boolean is_sample
    }
    festival_link {
        bigint id PK
        bigint festival_id FK
        varchar url
        varchar kind "OFFICIAL(지자체·주최), GOV_LIST(문체부 목록), TOURISM_ORG(관광공사), AGGREGATOR(모음 글)"
        datetime last_checked_at
        int last_status
        int fail_count "연속 실패 횟수(V8)"
    }
    member {
        bigint id PK
        varchar email UK
        varchar password_hash "Argon2id"
        varchar nickname
        varchar role "USER"
        datetime email_verified_at "nullable"
        varchar kakao_id UK "nullable, 선택 기능"
    }
    member_preference {
        bigint member_id PK
        varchar school_level "nullable"
    }
    member_interest_category {
        bigint member_id PK
        bigint category_id PK
    }
    member_interest_region {
        bigint member_id PK
        varchar region_code PK
    }
    bookmark {
        bigint id PK
        bigint member_id FK
        varchar target_type "CONTEST, FESTIVAL"
        bigint target_id
        datetime created_at "UK(member_id, target_type, target_id)"
    }
    notification_setting {
        bigint member_id PK
        boolean push_enabled
        boolean email_enabled
        boolean d7
        boolean d3
        boolean d1
        boolean d0
        boolean festival_eve
    }
    device_token {
        bigint id PK
        bigint member_id FK
        varchar token UK
        varchar platform "ANDROID, WEB"
        datetime last_seen_at
    }
    notification_log {
        bigint id PK
        bigint member_id FK "탈퇴 시 삭제"
        date send_date
        varchar channel "PUSH, EMAIL"
        varchar target_type
        bigint target_id
        varchar trigger_kind "D7, D3, D1, D0, FESTIVAL_EVE"
        varchar status "PENDING, SENT, FAILED, SKIPPED"
        varchar dedup_key UK "member+channel+target+trigger+기준 마감일"
    }
    recruit_post {
        bigint id PK
        bigint contest_id FK
        bigint member_id FK "UK(contest_id, member_id)"
        varchar roles
        int headcount
        varchar progress_mode
        varchar intro
        varchar openchat_url "허용 목록 형식만"
        datetime closed_at "nullable"
        datetime hidden_at "nullable"
    }
    abuse_report {
        bigint id PK
        bigint recruit_post_id FK
        bigint reporter_id FK "UK(post, reporter)"
        varchar reason
        varchar status
    }
    correction_report {
        bigint id PK
        varchar target_type "CONTEST, FESTIVAL"
        bigint target_id
        varchar description "R1 간단형 한 줄"
        varchar field "nullable, R2"
        varchar suggested_value "nullable, R2"
        varchar evidence_url "nullable"
        varchar status "CHECKED, PLANNED, DONE, REJECTED"
        varchar reject_reason "nullable"
        datetime resolved_at "nullable, 제보 처리 시간 지표"
    }
    feedback {
        bigint id PK
        varchar message
        varchar choice_answer
        varchar status
    }
    admin_user {
        bigint id PK
        varchar email UK
        varchar password_hash
        varchar totp_secret_enc "AES-GCM 암호화 저장"
        datetime last_login_at
    }
    admin_audit_log {
        bigint id PK
        bigint admin_id FK
        varchar action
        varchar target_type
        bigint target_id
        json diff
        datetime at
    }
    usage_event {
        bigint id PK
        varchar anon_id "기기별 임의 값, 회원과 연결 안 함"
        varchar type "FILTER_APPLY, DETAIL_VIEW, OUTBOUND_CLICK, SCHEDULE_VIEW..."
        json props
        datetime at
    }
```

## 핵심 인덱스 (8단계에서 EXPLAIN으로 확정, ADR-0025)

| 테이블 | 인덱스 | 쓰이는 조회 |
|---|---|---|
| contest | (apply_closes_at, id, hidden_at, apply_start) | 기본 목록(마감 임박순 + 커서)과 건수. `apply_closes_at`은 접수가 끝나는 시각을 담은 계산 열(V9) |
| contest | (apply_end_date, id) | 공고 달력, 찜 알림 대상 |
| contest | (created_at, id) | 최신 등록순 |
| contest | 상금순 인덱스는 만들지 않았다 | 상금순은 조건에 맞는 것을 읽어 정렬한다(8단계 보고서 "남은 것") |
| contest_target | (school_level, contest_id) | 학교급 필터 |
| contest_category | (category_id, contest_id) | 분야 필터 |
| contest_host_type | (host_type, contest_id) | 주최 유형 필터 |
| contest_participation | (type, contest_id) | 참가 형태 필터 |
| contest_region_restriction | (region_code, contest_id) | "지역 제한 없는 것만", 내 지역 |
| contest | FULLTEXT(title, host_name) ngram | 검색 |
| festival | (sido_code, start_date, end_date) | 지역별 수, 목록 |
| festival | (start_date, end_date) | 기간 |
| bookmark | UK(member_id, target_type, target_id), (target_type, target_id) | 찜, 알림 대상 추출 |
| notification_log | UK(dedup_key) | 중복 발송 방지 |

## 테이블을 이렇게 나눈 이유 (요약)

- **대회와 회차 분리**: 매년 열리는 대회를 묶어야 R3 시즌 예측("작년에는 11월")이 가능하다. 회차가 하나뿐인 공모전은 `series_id`가 비어도 된다.
- **일정 별도 테이블**: 단계 수가 공모전마다 다르다. 열로 두면 빈칸이 많고 "본선 장소" 같은 단계별 속성을 담을 수 없다.
- **자격 조건은 열로**: 필터와 알림에서 조건으로 써야 하므로 글이 아닌 값이어야 한다. 원문 요약은 따로 둔다. 지역 제한은 "부산·경남"처럼 여러 곳일 수 있어 별도 테이블로 둔다.
- **상태 미저장**: 날짜가 지나면 상태가 바뀌는데 저장하면 매일 갱신 배치가 필요하고 어긋날 수 있다.
- **찜은 한 테이블 + 종류 열**: 공모전과 축제 찜의 동작이 같다. 외래 키 제약을 못 거는 대신 애플리케이션에서 대상 존재를 검사한다(감수한 단점).
- **발송 기록의 유일 키에 기준 마감일 포함**: 마감일이 바뀌면 새 일정으로 다시 보낼 수 있고, 같은 일정으로는 두 번 보내지 않는다.
