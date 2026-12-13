-- 회원, 메일 토큰, 찜 (docs/erd.md, ADR-0020). 알림 설정·기기 토큰은 6단계.
-- 탈퇴하면 회원 행을 지우고, 딸린 행은 ON DELETE CASCADE로 함께 지운다.

CREATE TABLE member (
    id                BIGINT       NOT NULL AUTO_INCREMENT PRIMARY KEY,
    email             VARCHAR(254) NOT NULL COMMENT '소문자로 저장',
    password_hash     VARCHAR(200) NOT NULL COMMENT 'Argon2id',
    nickname          VARCHAR(20)  NULL,
    role              VARCHAR(10)  NOT NULL DEFAULT 'USER' COMMENT 'USER',
    email_verified_at DATETIME(6)  NULL,
    kakao_id          VARCHAR(50)  NULL COMMENT '선택 기능. 아직 쓰지 않는다',
    created_at        DATETIME(6)  NOT NULL,
    CONSTRAINT uk_member_email UNIQUE (email),
    CONSTRAINT uk_member_kakao UNIQUE (kakao_id)
);

CREATE TABLE member_preference (
    member_id    BIGINT      NOT NULL PRIMARY KEY,
    school_level VARCHAR(20) NULL COMMENT 'ELEMENTARY, MIDDLE, HIGH, UNIVERSITY, GENERAL',
    CONSTRAINT fk_preference_member FOREIGN KEY (member_id) REFERENCES member (id) ON DELETE CASCADE
);

CREATE TABLE member_interest_category (
    member_id   BIGINT NOT NULL,
    category_id BIGINT NOT NULL,
    PRIMARY KEY (member_id, category_id),
    CONSTRAINT fk_interest_category_member FOREIGN KEY (member_id) REFERENCES member (id) ON DELETE CASCADE,
    CONSTRAINT fk_interest_category_category FOREIGN KEY (category_id) REFERENCES category (id) ON DELETE CASCADE
);

CREATE TABLE member_interest_region (
    member_id   BIGINT      NOT NULL,
    region_code VARCHAR(10) NOT NULL,
    PRIMARY KEY (member_id, region_code),
    CONSTRAINT fk_interest_region_member FOREIGN KEY (member_id) REFERENCES member (id) ON DELETE CASCADE,
    CONSTRAINT fk_interest_region_region FOREIGN KEY (region_code) REFERENCES region (code) ON DELETE CASCADE
);

CREATE TABLE member_token (
    id         BIGINT      NOT NULL AUTO_INCREMENT PRIMARY KEY,
    member_id  BIGINT      NOT NULL,
    purpose    VARCHAR(20) NOT NULL COMMENT 'EMAIL_VERIFY, PASSWORD_RESET',
    token_hash CHAR(64)    NOT NULL COMMENT 'SHA-256. 원문은 메일에만 있다',
    expires_at DATETIME(6) NOT NULL,
    used_at    DATETIME(6) NULL,
    created_at DATETIME(6) NOT NULL,
    CONSTRAINT uk_member_token_hash UNIQUE (token_hash),
    INDEX ix_member_token_member (member_id, purpose),
    CONSTRAINT fk_member_token_member FOREIGN KEY (member_id) REFERENCES member (id) ON DELETE CASCADE
);

CREATE TABLE bookmark (
    id          BIGINT      NOT NULL AUTO_INCREMENT PRIMARY KEY,
    member_id   BIGINT      NOT NULL,
    target_type VARCHAR(10) NOT NULL COMMENT 'CONTEST, FESTIVAL',
    target_id   BIGINT      NOT NULL COMMENT '종류가 둘이라 외래 키는 걸지 않는다(erd.md)',
    created_at  DATETIME(6) NOT NULL,
    CONSTRAINT uk_bookmark UNIQUE (member_id, target_type, target_id),
    INDEX ix_bookmark_target (target_type, target_id),
    CONSTRAINT fk_bookmark_member FOREIGN KEY (member_id) REFERENCES member (id) ON DELETE CASCADE
);
