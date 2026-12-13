-- 8단계 측정 1(인덱스 없이)의 기록. V8까지의 스키마에서 조회용 보조 인덱스를 뺀다. 부하 시험용 DB에서만 돌린다.
-- 기본 키와 외래 키가 쓰는 인덱스는 뺄 수 없어 그대로 둔다.
ALTER TABLE contest DROP INDEX ix_contest_deadline, DROP INDEX ix_contest_latest;
ALTER TABLE contest_target DROP INDEX ix_contest_target_level;
ALTER TABLE contest_participation DROP INDEX ix_contest_participation_type;
ALTER TABLE contest_host_type DROP INDEX ix_contest_host_type;
ALTER TABLE bookmark DROP INDEX ix_bookmark_target;
