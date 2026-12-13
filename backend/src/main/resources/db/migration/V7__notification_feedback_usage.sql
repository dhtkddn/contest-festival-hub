-- 알림 설정·기기 토큰·발송 기록, 의견, 사용 기록 (docs/erd.md, ADR-0021).

-- 행이 없으면 기본값(코드의 NotificationSettings.DEFAULT)으로 본다.
CREATE TABLE notification_setting (
    member_id     BIGINT      NOT NULL PRIMARY KEY,
    push_enabled  BOOLEAN     NOT NULL,
    email_enabled BOOLEAN     NOT NULL,
    d7            BOOLEAN     NOT NULL,
    d3            BOOLEAN     NOT NULL,
    d1            BOOLEAN     NOT NULL,
    d0            BOOLEAN     NOT NULL,
    festival_eve  BOOLEAN     NOT NULL,
    updated_at    DATETIME(6) NOT NULL,
    CONSTRAINT fk_notification_setting_member FOREIGN KEY (member_id) REFERENCES member (id) ON DELETE CASCADE
);

CREATE TABLE device_token (
    id           BIGINT       NOT NULL AUTO_INCREMENT PRIMARY KEY,
    member_id    BIGINT       NOT NULL,
    token        VARCHAR(512) NOT NULL COMMENT '푸시 서비스가 준 기기 토큰',
    platform     VARCHAR(10)  NOT NULL COMMENT 'ANDROID, WEB',
    last_seen_at DATETIME(6)  NOT NULL,
    CONSTRAINT uk_device_token UNIQUE (token),
    INDEX ix_device_token_member (member_id),
    CONSTRAINT fk_device_token_member FOREIGN KEY (member_id) REFERENCES member (id) ON DELETE CASCADE
);

-- 보내기 전에 먼저 넣는다. dedup_key 유니크가 같은 알림의 두 번째 발송을 막는다.
CREATE TABLE notification_log (
    id           BIGINT       NOT NULL AUTO_INCREMENT PRIMARY KEY,
    member_id    BIGINT       NOT NULL,
    send_date    DATE         NOT NULL,
    channel      VARCHAR(10)  NOT NULL COMMENT 'EMAIL, PUSH',
    target_type  VARCHAR(10)  NOT NULL COMMENT 'CONTEST, FESTIVAL',
    target_id    BIGINT       NOT NULL,
    trigger_kind VARCHAR(15)  NOT NULL COMMENT 'D7, D3, D1, D0, FESTIVAL_EVE',
    status       VARCHAR(10)  NOT NULL COMMENT 'PENDING, SENT, FAILED',
    dedup_key    VARCHAR(100) NOT NULL COMMENT '회원|수단|종류|대상|시점|기준일',
    created_at   DATETIME(6)  NOT NULL,
    CONSTRAINT uk_notification_dedup UNIQUE (dedup_key),
    INDEX ix_notification_log_member (member_id, send_date),
    CONSTRAINT fk_notification_log_member FOREIGN KEY (member_id) REFERENCES member (id) ON DELETE CASCADE
);

-- 로그인 없이 받는다. 누가 보냈는지는 저장하지 않는다(횟수 제한은 Redis의 해시 키로만).
CREATE TABLE feedback (
    id            BIGINT       NOT NULL AUTO_INCREMENT PRIMARY KEY,
    message       VARCHAR(500) NOT NULL,
    choice_answer VARCHAR(20)  NULL COMMENT 'FOUND, PARTLY, NOT_FOUND',
    status        VARCHAR(10)  NOT NULL DEFAULT 'NEW' COMMENT 'NEW, CHECKED, PLANNED, DONE, REJECTED',
    reject_reason VARCHAR(200) NULL,
    created_at    DATETIME(6)  NOT NULL,
    resolved_at   DATETIME(6)  NULL,
    INDEX ix_feedback_status (status, id)
);

-- 개인 식별 없는 사용 기록. anon_id는 기기에서 만든 임의 값이고 회원과 잇지 않는다.
CREATE TABLE usage_event (
    id      BIGINT      NOT NULL AUTO_INCREMENT PRIMARY KEY,
    anon_id CHAR(36)    NOT NULL,
    type    VARCHAR(30) NOT NULL,
    props   JSON        NULL,
    at      DATETIME(6) NOT NULL,
    INDEX ix_usage_event_type_at (type, at)
);
