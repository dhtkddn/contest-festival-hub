#!/usr/bin/env bash
# 백업 파일을 풀어 DB에 넣는다.
#   restore.sh <백업 파일> <age 비밀 키 파일>              확인용 DB(<DB이름>_restore_check)에 넣고 행 수를 보여 준다. 운영 DB는 건드리지 않는다
#   restore.sh <백업 파일> <age 비밀 키 파일> --into-live  운영 DB를 백업 내용으로 바꾼다(DB 이름을 직접 쳐야 진행한다)
#
# 운영 DB에 넣을 때의 안전장치
#   1. 먼저 파일이 풀리는지 본다. 키가 틀리거나 파일이 깨졌으면 아무것도 건드리지 않고 멈춘다.
#   2. 지금 운영 DB를 먼저 백업한다(backup.sh). 잘못 넣었으면 그 파일로 다시 돌아올 수 있다.
#   3. 중간에 실패해도 API는 다시 올린다.
# 비밀 키 파일은 내 컴퓨터에서 잠깐 가져와 쓰고, 끝나면 서버에서 지운다(shred -u).
source "$(dirname "$0")/lib.sh"
require_env_file
ensure_dirs
FILE="${1:-}"; KEY="${2:-}"; MODE="${3:-}"
[ -f "$FILE" ] && [ -f "$KEY" ] || die "쓰기: restore.sh <백업 파일> <age 비밀 키 파일> [--into-live]"
DB_NAME="$(env_value DB_NAME yeollimpyo)"
DB_USER="$(env_value DB_USERNAME yeollimpyo)"

# mysql의 "명령줄에 비밀번호" 경고만 지우고 진짜 오류는 보여 준다
mysql_root() {
  compose exec -T mysql sh -c 'exec mysql -uroot -p"$MYSQL_ROOT_PASSWORD" "$@"' sh "$@" \
    2> >(grep -v "Using a password" >&2)
}

# 1. 풀어 본다(운영 DB를 건드리기 전에). 푼 파일은 backups 폴더(700)에 잠깐 두고 끝나면 지운다
PLAIN="$(mktemp "$YLP_HOME/backups/restore-XXXXXX.sql")"
ACTIVE=""; STOPPED=0
cleanup() {
  rm -f "$PLAIN"
  if [ "$STOPPED" = "1" ] && [ -n "$ACTIVE" ]; then
    compose --profile "$ACTIVE" start "api-$ACTIVE" >/dev/null 2>&1 || log "API를 다시 올리지 못했습니다: docker ps 로 확인하세요."
  fi
}
trap cleanup EXIT
age -d -i "$KEY" "$FILE" 2>/dev/null | gunzip > "$PLAIN" 2>/dev/null \
  || die "백업 파일을 풀지 못했습니다(키가 다르거나 파일이 깨졌습니다). 아무것도 바꾸지 않았습니다."
grep -q "CREATE TABLE" "$PLAIN" || die "푼 내용이 DB 백업이 아닙니다. 아무것도 바꾸지 않았습니다."

if [ "$MODE" = "--into-live" ]; then
  TARGET="$DB_NAME"
  printf '운영 DB "%s"의 내용을 백업으로 바꿉니다. 지금 내용은 사라집니다(먼저 지금 상태를 백업해 둡니다).\n계속하려면 DB 이름을 그대로 입력하세요: ' "$DB_NAME"
  read -r answer
  [ "$answer" = "$DB_NAME" ] || die "입력이 달라 멈췄습니다."
  # 배포와 겹치지 않게 같은 잠금을 잡는다
  exec 9> "$YLP_HOME/state/deploy.lock"
  flock -n 9 || die "배포가 진행 중입니다. 끝난 뒤 다시 하세요."
  # 2. 지금 상태를 먼저 백업한다
  "$SCRIPTS_DIR/backup.sh" || die "지금 상태를 백업하지 못해 멈췄습니다. 아무것도 바꾸지 않았습니다."
  ACTIVE="$(active_color)"
  if [ -n "$ACTIVE" ]; then compose --profile "$ACTIVE" stop -t 30 "api-$ACTIVE" >/dev/null; STOPPED=1; fi
else
  TARGET="${DB_NAME}_restore_check"
fi

log "복구 대상 DB: $TARGET"
mysql_root -e "DROP DATABASE IF EXISTS \`$TARGET\`; CREATE DATABASE \`$TARGET\` CHARACTER SET utf8mb4 COLLATE utf8mb4_0900_ai_ci; GRANT ALL ON \`$TARGET\`.* TO '$DB_USER'@'%';"
# 덤프에는 DB 이름이 들어 있지 않다(backup.sh가 그렇게 만든다). 그래서 어느 DB에든 넣을 수 있다
mysql_root "$TARGET" < "$PLAIN" || die "복구 실패. 운영 DB에 넣던 중이었다면 방금 만든 백업(가장 새 파일)으로 다시 실행하세요."

log "복구한 DB의 행 수:"
for t in contest festival member bookmark feedback flyway_schema_history; do
  printf '  %-24s %s\n' "$t" "$(mysql_root -N -e "SELECT COUNT(*) FROM \`$TARGET\`.\`$t\`")"
done

if [ "$MODE" = "--into-live" ]; then
  log "운영 DB를 바꿨습니다. API를 다시 올립니다. 화면에서 확인하세요."
else
  log "확인용 DB($TARGET)에 넣었습니다. 운영 DB는 그대로입니다. 확인용 DB는 다음 실행 때 새로 만들어집니다."
fi
