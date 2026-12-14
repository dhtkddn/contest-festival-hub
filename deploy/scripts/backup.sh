#!/usr/bin/env bash
# DB를 백업한다. cron이 하루 한 번 부른다. 쓰기: backup.sh
#
#  - mysqldump → gzip → age로 암호화 → $YLP_HOME/backups/ylp-<날짜>.sql.gz.age (최근 14개만 둔다)
#  - 암호화는 공개 키(.env의 BACKUP_AGE_RECIPIENT)로 한다. 푸는 키는 서버에 두지 않는다:
#    서버가 털려도 백업을 읽을 수 없고, 복구할 때만 내 컴퓨터에서 키를 가져온다.
#  - .env에 BACKUP_RCLONE_REMOTE(예: r2:yeollimpyo-backup)가 있으면 서버 밖 저장소로도 올린다.
#  - 끝나면 BACKUP_PING_URL(예: healthchecks.io 주소)을 부른다. 하루 넘게 안 불리면 그쪽에서 알림이 온다.
source "$(dirname "$0")/lib.sh"
require_env_file
ensure_dirs
RECIPIENT="$(env_value BACKUP_AGE_RECIPIENT)"
[ -n "$RECIPIENT" ] || die ".env에 BACKUP_AGE_RECIPIENT(age 공개 키)가 없습니다. docs/deploy.md '백업' 참고."
DB_NAME="$(env_value DB_NAME yeollimpyo)"
OUT="$YLP_HOME/backups/ylp-$(date '+%Y%m%d-%H%M%S').sql.gz.age"

fail() { rm -f "$OUT.tmp"; notify "열림표 백업 실패: $1"; exit 1; }

# 비밀번호는 컨테이너 안의 환경 변수에서 읽는다(명령줄에 드러나지 않게)
compose exec -T mysql sh -c \
  'exec mysqldump -uroot -p"$MYSQL_ROOT_PASSWORD" --single-transaction --routines --triggers --no-tablespaces "$1"' \
  sh "$DB_NAME" 2> "$YLP_HOME/state/last-backup.err" | gzip -9 | age -r "$RECIPIENT" -o "$OUT.tmp" \
  || fail "덤프 또는 암호화"
ERR="$(grep -v "Using a password" "$YLP_HOME/state/last-backup.err" | head -n 1 || true)"
[ -z "$ERR" ] || fail "mysqldump 오류: $ERR"
SIZE="$(stat -c '%s' "$OUT.tmp")"
[ "$SIZE" -gt 2000 ] || fail "백업 파일이 너무 작습니다(${SIZE}바이트)"
mv "$OUT.tmp" "$OUT"
chmod 600 "$OUT"
log "백업: $OUT (${SIZE}바이트)"

ls -1t "$YLP_HOME"/backups/ylp-*.sql.gz.age | tail -n +15 | xargs -r rm -f

REMOTE="$(env_value BACKUP_RCLONE_REMOTE)"
if [ -n "$REMOTE" ]; then
  rclone copy "$OUT" "$REMOTE" --quiet || fail "서버 밖 저장소로 올리기"
  # 서버 밖에는 30일치를 둔다
  rclone delete "$REMOTE" --min-age 30d --include 'ylp-*.sql.gz.age' --quiet || true
  log "서버 밖 저장소에 올렸습니다: $REMOTE"
else
  log "주의: BACKUP_RCLONE_REMOTE가 없어 서버 안에만 두었습니다."
fi

PING="$(env_value BACKUP_PING_URL)"
[ -z "$PING" ] || curl -fsS -m 10 "$PING" >/dev/null 2>&1 || log "백업 확인 주소를 부르지 못했습니다."
