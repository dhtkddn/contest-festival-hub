#!/usr/bin/env bash
# 백업 파일을 풀어 DB에 넣는다.
#   restore.sh <백업 파일> <age 비밀 키 파일>              확인용 DB(<DB이름>_restore_check)에 넣고 행 수를 보여 준다. 운영 DB는 건드리지 않는다
#   restore.sh <백업 파일> <age 비밀 키 파일> --into-live  운영 DB를 백업 내용으로 바꾼다(되돌릴 수 없다. DB 이름을 직접 쳐야 진행한다)
#
# 비밀 키 파일은 내 컴퓨터에서 잠깐 가져와 쓰고, 끝나면 서버에서 지운다(shred -u).
source "$(dirname "$0")/lib.sh"
require_env_file
FILE="${1:-}"; KEY="${2:-}"; MODE="${3:-}"
[ -f "$FILE" ] && [ -f "$KEY" ] || die "쓰기: restore.sh <백업 파일> <age 비밀 키 파일> [--into-live]"
DB_NAME="$(env_value DB_NAME yeollimpyo)"
DB_USER="$(env_value DB_USERNAME yeollimpyo)"

mysql_root() { compose exec -T mysql sh -c 'exec mysql -uroot -p"$MYSQL_ROOT_PASSWORD" "$@" 2>/dev/null' sh "$@"; }

if [ "$MODE" = "--into-live" ]; then
  TARGET="$DB_NAME"
  printf '운영 DB "%s"의 내용을 백업으로 바꿉니다. 지금 내용은 사라집니다.\n계속하려면 DB 이름을 그대로 입력하세요: ' "$DB_NAME"
  read -r answer
  [ "$answer" = "$DB_NAME" ] || die "입력이 달라 멈췄습니다."
  ACTIVE="$(active_color)"
  [ -z "$ACTIVE" ] || compose --profile "$ACTIVE" stop -t 30 "api-$ACTIVE"
else
  TARGET="${DB_NAME}_restore_check"
fi

log "복구 대상 DB: $TARGET"
mysql_root -e "DROP DATABASE IF EXISTS \`$TARGET\`; CREATE DATABASE \`$TARGET\` CHARACTER SET utf8mb4 COLLATE utf8mb4_0900_ai_ci; GRANT ALL ON \`$TARGET\`.* TO '$DB_USER'@'%';"
# 덤프에는 DB 이름이 들어 있지 않다(backup.sh가 그렇게 만든다). 그래서 어느 DB에든 넣을 수 있다
age -d -i "$KEY" "$FILE" | gunzip | mysql_root "$TARGET" || die "복구 실패"

log "복구한 DB의 행 수:"
for t in contest festival member bookmark feedback flyway_schema_history; do
  printf '  %-24s %s\n' "$t" "$(mysql_root -N -e "SELECT COUNT(*) FROM \`$TARGET\`.\`$t\`")"
done

if [ "$MODE" = "--into-live" ]; then
  [ -z "$ACTIVE" ] || compose --profile "$ACTIVE" start "api-$ACTIVE"
  log "운영 DB를 바꿨습니다. 화면에서 확인하세요."
else
  log "확인용 DB($TARGET)에 넣었습니다. 운영 DB는 그대로입니다. 확인용 DB는 다음 실행 때 새로 만들어집니다."
fi
