-- 8단계(성능). "아직 마감 안 됨" 조건과 마감 임박순 정렬이 인덱스를 타게 한다(ADR-0025).
-- 전에는 조건이 (마감일 > 오늘 OR (마감일 = 오늘 AND 마감 시각 ...)), 정렬이 COALESCE(마감 시각, 23:59:59)라서
-- 인덱스로 범위를 좁히지도, 정렬을 건너뛰지도 못했다(매번 전체를 읽고 정렬).
-- 접수가 끝나는 시각을 한 열로 만든다. 규칙은 ContestPeriod.deadline()과 같다: 마감 시각이 없으면 다음 날 00:00.
ALTER TABLE contest
    ADD COLUMN apply_closes_at DATETIME
        GENERATED ALWAYS AS (IF(apply_end_time IS NULL,
                                TIMESTAMP(apply_end_date + INTERVAL 1 DAY),
                                TIMESTAMP(apply_end_date, apply_end_time))) STORED NOT NULL
        COMMENT '접수가 끝나는 시각(이 시각부터 마감). 계산 열';

-- 숨김 여부(hidden_at)를 인덱스 맨 앞에 두지 않는다. 거의 모든 행이 NULL이라 좁혀 주지 못하는데,
-- MySQL은 "hidden_at IS NULL로 찾기"를 싸다고 보고 그 인덱스로 전체를 하나씩 읽는 계획을 골랐다(인덱스가 없을 때보다 3배 느렸다).
DROP INDEX ix_contest_deadline ON contest;
DROP INDEX ix_contest_latest ON contest;

-- 마감 임박순 목록과 건수: apply_closes_at(범위·정렬) → id(같은 시각일 때 순서). hidden_at, apply_start는 건수 세기가 표를 읽지 않게 하려고 넣는다.
CREATE INDEX ix_contest_closes ON contest (apply_closes_at, id, hidden_at, apply_start);
-- 공고 달력(그 달에 마감), 찜 알림(며칠 뒤 마감)
CREATE INDEX ix_contest_end_date ON contest (apply_end_date, id);
-- 최신순
CREATE INDEX ix_contest_created ON contest (created_at, id);
