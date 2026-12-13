-- 관리자 계정, 관리자 작업 기록, 축제 링크 점검 실패 횟수 (docs/erd.md, ADR-0022).

-- 직접 가입할 수 없다. 서버 명령(create-admin)으로만 만든다.
CREATE TABLE admin_user (
    id              BIGINT       NOT NULL AUTO_INCREMENT PRIMARY KEY,
    email           VARCHAR(254) NOT NULL,
    password_hash   VARCHAR(200) NOT NULL COMMENT 'Argon2id',
    totp_secret_enc VARCHAR(200) NOT NULL COMMENT 'AES-GCM으로 암호화한 TOTP 비밀 값',
    created_at      DATETIME(6)  NOT NULL,
    last_login_at   DATETIME(6)  NULL,
    CONSTRAINT uk_admin_user_email UNIQUE (email)
);

-- 관리자가 한 등록·수정·숨김·가져오기·처리 상태 변경을 남긴다. 지우거나 고치는 기능은 만들지 않는다.
CREATE TABLE admin_audit_log (
    id          BIGINT      NOT NULL AUTO_INCREMENT PRIMARY KEY,
    admin_id    BIGINT      NOT NULL,
    action      VARCHAR(30) NOT NULL,
    target_type VARCHAR(20) NOT NULL,
    target_id   BIGINT      NULL,
    diff        JSON        NULL COMMENT '바꾼 뒤의 값',
    at          DATETIME(6) NOT NULL,
    INDEX ix_audit_at (at),
    CONSTRAINT fk_audit_admin FOREIGN KEY (admin_id) REFERENCES admin_user (id)
);

ALTER TABLE festival_link ADD COLUMN fail_count INT NOT NULL DEFAULT 0;
