-- 8단계 측정 2a의 기록. 원래 스키마(Flyway V2, V5)의 인덱스를 되돌린다. 이 상태가 인덱스 없을 때보다 느렸다(docs/performance).
ALTER TABLE contest ADD INDEX ix_contest_deadline (hidden_at, apply_end_date, id), ADD INDEX ix_contest_latest (hidden_at, created_at, id);
ALTER TABLE contest_target ADD INDEX ix_contest_target_level (school_level, contest_id);
ALTER TABLE contest_participation ADD INDEX ix_contest_participation_type (type, contest_id);
ALTER TABLE contest_host_type ADD INDEX ix_contest_host_type (host_type, contest_id);
ALTER TABLE bookmark ADD INDEX ix_bookmark_target (target_type, target_id);
