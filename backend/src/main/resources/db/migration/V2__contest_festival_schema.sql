-- 공모전·축제·지역·분야 테이블 (docs/erd.md, ADR-0013).
-- 회원·찜·알림 테이블은 쓰는 단계(5~6단계)의 마이그레이션에서 추가한다.
-- 시각은 KST로 저장한다(JDBC serverTimezone=Asia/Seoul, MySQL default-time-zone +09:00).

CREATE TABLE region (
    code          VARCHAR(10)  NOT NULL PRIMARY KEY COMMENT '행정표준코드: 시도 2자리, 시군구 5자리',
    parent_code   VARCHAR(10)  NULL,
    name          VARCHAR(50)  NOT NULL COMMENT '현재 공식 이름',
    short_name    VARCHAR(20)  NULL COMMENT '줄임 이름(서울, 충남)',
    level         VARCHAR(10)  NOT NULL COMMENT 'SIDO, SIGUNGU',
    former_names  VARCHAR(200) NULL COMMENT '이전 이름들, 쉼표 구분. 가져오기 매칭용',
    CONSTRAINT fk_region_parent FOREIGN KEY (parent_code) REFERENCES region (code)
);

CREATE TABLE category (
    id          BIGINT       NOT NULL AUTO_INCREMENT PRIMARY KEY,
    parent_id   BIGINT       NULL,
    code        VARCHAR(10)  NULL COMMENT '시트 분야 ID(C101). 대분류는 NULL',
    name        VARCHAR(50)  NOT NULL,
    description VARCHAR(200) NULL COMMENT '관리자 화면 도움말',
    sort_order  INT          NOT NULL,
    CONSTRAINT uk_category_code UNIQUE (code),
    CONSTRAINT uk_category_parent_name UNIQUE (parent_id, name),
    CONSTRAINT fk_category_parent FOREIGN KEY (parent_id) REFERENCES category (id)
);

CREATE TABLE contest_series (
    id          BIGINT       NOT NULL AUTO_INCREMENT PRIMARY KEY,
    name        VARCHAR(200) NOT NULL,
    host_name   VARCHAR(200) NULL,
    created_at  DATETIME(6)  NOT NULL DEFAULT CURRENT_TIMESTAMP(6),
    updated_at  DATETIME(6)  NOT NULL DEFAULT CURRENT_TIMESTAMP(6) ON UPDATE CURRENT_TIMESTAMP(6),
    created_by  VARCHAR(50)  NULL,
    updated_by  VARCHAR(50)  NULL,
    hidden_at   DATETIME(6)  NULL
);

CREATE TABLE contest (
    id                       BIGINT        NOT NULL AUTO_INCREMENT PRIMARY KEY,
    series_id                BIGINT        NULL,
    import_key               VARCHAR(50)   NULL COMMENT '가져오기 중복 방지(sheet:K0001, sample:1)',
    title                    VARCHAR(200)  NOT NULL,
    round_no                 INT           NULL,
    host_name                VARCHAR(300)  NOT NULL,
    organizer_name           VARCHAR(300)  NULL,
    team_min                 INT           NULL,
    team_max                 INT           NULL,
    recruit_count            INT           NULL,
    progress_mode            VARCHAR(20)   NULL COMMENT 'ONLINE, OFFLINE, HYBRID, SUBMISSION',
    apply_start              DATETIME(6)   NULL,
    apply_end_date           DATE          NOT NULL,
    apply_end_time           TIME          NULL COMMENT 'NULL이면 23:59',
    first_come               BOOLEAN       NOT NULL DEFAULT FALSE,
    age_min                  INT           NULL,
    age_max                  INT           NULL,
    age_basis                VARCHAR(20)   NULL COMMENT 'MAN_AGE, YEAR_AGE',
    birth_from               DATE          NULL,
    birth_to                 DATE          NULL,
    region_restriction_text  VARCHAR(200)  NULL,
    affiliation_restricted   BOOLEAN       NOT NULL DEFAULT FALSE,
    affiliation_text         VARCHAR(300)  NULL,
    eligibility_raw          TEXT          NULL,
    total_prize_krw          BIGINT        NULL,
    benefits                 VARCHAR(300)  NULL,
    apply_method             VARCHAR(200)  NULL,
    entry_fee                VARCHAR(200)  NULL,
    internal_note            VARCHAR(500)  NULL,
    source_url               VARCHAR(1000) NULL,
    last_verified_on         DATE          NULL,
    is_sample                BOOLEAN       NOT NULL DEFAULT FALSE,
    created_at               DATETIME(6)   NOT NULL DEFAULT CURRENT_TIMESTAMP(6),
    updated_at               DATETIME(6)   NOT NULL DEFAULT CURRENT_TIMESTAMP(6) ON UPDATE CURRENT_TIMESTAMP(6),
    created_by               VARCHAR(50)   NULL,
    updated_by               VARCHAR(50)   NULL,
    hidden_at                DATETIME(6)   NULL,
    CONSTRAINT uk_contest_import_key UNIQUE (import_key),
    CONSTRAINT fk_contest_series FOREIGN KEY (series_id) REFERENCES contest_series (id),
    CONSTRAINT ck_contest_team CHECK (team_min IS NULL OR team_max IS NULL OR team_min <= team_max),
    CONSTRAINT ck_contest_age CHECK (age_min IS NULL OR age_max IS NULL OR age_min <= age_max)
);
-- 목록 기본 정렬(마감 임박순)과 커서. 나머지 인덱스는 8단계 EXPLAIN으로 확정한다.
CREATE INDEX ix_contest_deadline ON contest (hidden_at, apply_end_date, id);
CREATE INDEX ix_contest_latest ON contest (hidden_at, created_at, id);

CREATE TABLE contest_category (
    contest_id  BIGINT NOT NULL,
    category_id BIGINT NOT NULL,
    PRIMARY KEY (contest_id, category_id),
    INDEX ix_contest_category_category (category_id, contest_id),
    CONSTRAINT fk_cc_contest FOREIGN KEY (contest_id) REFERENCES contest (id) ON DELETE CASCADE,
    CONSTRAINT fk_cc_category FOREIGN KEY (category_id) REFERENCES category (id)
);

CREATE TABLE contest_target (
    contest_id   BIGINT      NOT NULL,
    school_level VARCHAR(20) NOT NULL COMMENT 'ELEMENTARY, MIDDLE, HIGH, UNIVERSITY, GENERAL',
    PRIMARY KEY (contest_id, school_level),
    INDEX ix_contest_target_level (school_level, contest_id),
    CONSTRAINT fk_ct_contest FOREIGN KEY (contest_id) REFERENCES contest (id) ON DELETE CASCADE
);

CREATE TABLE contest_participation (
    contest_id BIGINT      NOT NULL,
    type       VARCHAR(20) NOT NULL COMMENT 'INDIVIDUAL, TEAM, ORGANIZATION',
    PRIMARY KEY (contest_id, type),
    INDEX ix_contest_participation_type (type, contest_id),
    CONSTRAINT fk_cp_contest FOREIGN KEY (contest_id) REFERENCES contest (id) ON DELETE CASCADE
);

CREATE TABLE contest_host_type (
    contest_id BIGINT      NOT NULL,
    host_type  VARCHAR(20) NOT NULL COMMENT 'GOV, PUBLIC, COMPANY, UNIVERSITY, NONPROFIT',
    PRIMARY KEY (contest_id, host_type),
    INDEX ix_contest_host_type (host_type, contest_id),
    CONSTRAINT fk_cht_contest FOREIGN KEY (contest_id) REFERENCES contest (id) ON DELETE CASCADE
);

CREATE TABLE contest_region_restriction (
    contest_id  BIGINT      NOT NULL,
    region_code VARCHAR(10) NOT NULL,
    PRIMARY KEY (contest_id, region_code),
    INDEX ix_crr_region (region_code, contest_id),
    CONSTRAINT fk_crr_contest FOREIGN KEY (contest_id) REFERENCES contest (id) ON DELETE CASCADE,
    CONSTRAINT fk_crr_region FOREIGN KEY (region_code) REFERENCES region (code)
);

CREATE TABLE contest_schedule (
    id          BIGINT       NOT NULL AUTO_INCREMENT PRIMARY KEY,
    contest_id  BIGINT       NOT NULL,
    kind        VARCHAR(20)  NOT NULL COMMENT 'APPLY, BRIEFING, PRELIM, FINAL, ANNOUNCE, ETC',
    label       VARCHAR(100) NOT NULL,
    start_date  DATE         NULL,
    end_date    DATE         NULL,
    at_time     TIME         NULL,
    method      VARCHAR(20)  NULL COMMENT 'ONLINE, OFFLINE, POSTAL, MIXED',
    method_text VARCHAR(100) NULL,
    place       VARCHAR(200) NULL,
    memo        VARCHAR(300) NULL,
    sort_order  INT          NOT NULL,
    INDEX ix_schedule_contest (contest_id, sort_order),
    CONSTRAINT fk_schedule_contest FOREIGN KEY (contest_id) REFERENCES contest (id) ON DELETE CASCADE
);

CREATE TABLE contest_link (
    id              BIGINT        NOT NULL AUTO_INCREMENT PRIMARY KEY,
    contest_id      BIGINT        NOT NULL,
    url             VARCHAR(1000) NOT NULL,
    kind            VARCHAR(20)   NOT NULL COMMENT 'OFFICIAL_APPLY, OFFICIAL_NOTICE, OFFICIAL_HOME, AGGREGATOR, PRESS, OTHER',
    is_primary      BOOLEAN       NOT NULL DEFAULT FALSE,
    verified_on     DATE          NULL,
    last_checked_at DATETIME(6)   NULL,
    last_status     INT           NULL,
    fail_count      INT           NOT NULL DEFAULT 0,
    INDEX ix_contest_link_contest (contest_id),
    CONSTRAINT fk_link_contest FOREIGN KEY (contest_id) REFERENCES contest (id) ON DELETE CASCADE
);

CREATE TABLE festival (
    id               BIGINT        NOT NULL AUTO_INCREMENT PRIMARY KEY,
    name             VARCHAR(200)  NOT NULL,
    sido_code        VARCHAR(10)   NOT NULL,
    sigungu_code     VARCHAR(10)   NULL,
    sigungu_name     VARCHAR(50)   NULL COMMENT '시군구 코드를 아직 못 찾았을 때의 원문(4단계에서 코드로 바꿈)',
    place            VARCHAR(300)  NULL,
    road_address     VARCHAR(300)  NULL,
    jibun_address    VARCHAR(300)  NULL,
    latitude         DECIMAL(10,7) NULL,
    longitude        DECIMAL(10,7) NULL,
    start_date       DATE          NOT NULL,
    end_date         DATE          NULL,
    opening_hours    VARCHAR(200)  NULL,
    fee              VARCHAR(200)  NULL,
    contact          VARCHAR(100)  NULL,
    organizer        VARCHAR(300)  NULL,
    note             VARCHAR(500)  NULL,
    source           VARCHAR(20)   NOT NULL COMMENT 'PUBLIC_DATA, ADMIN, SHEET, SAMPLE',
    source_url       VARCHAR(1000) NULL,
    source_key       VARCHAR(100)  NULL,
    last_verified_on DATE          NULL,
    is_sample        BOOLEAN       NOT NULL DEFAULT FALSE,
    created_at       DATETIME(6)   NOT NULL DEFAULT CURRENT_TIMESTAMP(6),
    updated_at       DATETIME(6)   NOT NULL DEFAULT CURRENT_TIMESTAMP(6) ON UPDATE CURRENT_TIMESTAMP(6),
    created_by       VARCHAR(50)   NULL,
    updated_by       VARCHAR(50)   NULL,
    hidden_at        DATETIME(6)   NULL,
    CONSTRAINT uk_festival_source_key UNIQUE (source, source_key),
    INDEX ix_festival_region_period (sido_code, start_date, end_date),
    INDEX ix_festival_period (start_date, end_date),
    CONSTRAINT fk_festival_sido FOREIGN KEY (sido_code) REFERENCES region (code),
    CONSTRAINT fk_festival_sigungu FOREIGN KEY (sigungu_code) REFERENCES region (code)
);

CREATE TABLE festival_link (
    id              BIGINT        NOT NULL AUTO_INCREMENT PRIMARY KEY,
    festival_id     BIGINT        NOT NULL,
    url             VARCHAR(1000) NOT NULL,
    kind            VARCHAR(20)   NOT NULL COMMENT 'OFFICIAL, GOV_LIST, TOURISM_ORG, AGGREGATOR',
    is_primary      BOOLEAN       NOT NULL DEFAULT FALSE,
    verified_on     DATE          NULL,
    last_checked_at DATETIME(6)   NULL,
    last_status     INT           NULL,
    INDEX ix_festival_link_festival (festival_id),
    CONSTRAINT fk_flink_festival FOREIGN KEY (festival_id) REFERENCES festival (id) ON DELETE CASCADE
);
