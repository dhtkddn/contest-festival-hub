#!/usr/bin/env bash
# 서버에서 앱의 명령을 돌린다(웹 서버 없이 한 번 실행하고 끝난다).
#   app-command.sh create-admin --app.admin.email=<이메일>     관리자 만들기. 비밀번호는 물어볼 때 입력한다(기록에 남지 않는다)
#   app-command.sh import-festivals --app.import.file=/import/<파일>   $YLP_HOME/import/에 둔 CSV를 넣는다
#   app-command.sh import-initial | check-links | send-notifications
source "$(dirname "$0")/lib.sh"
require_env_file
COMMAND="${1:-}"; shift || true
[ -n "$COMMAND" ] || die "쓰기: app-command.sh <명령> [옵션]"
COLOR="$(active_color)"
[ -n "$COLOR" ] || die "먼저 deploy.sh로 한 번 배포하세요."
mkdir -p "$YLP_HOME/import"

ARGS=()
if [ "$COMMAND" = "create-admin" ]; then
  printf '관리자 비밀번호(12자 이상, 화면에 보이지 않습니다): '
  read -rs ADMIN_PASSWORD; echo
  export ADMIN_PASSWORD
  ARGS=(-e ADMIN_PASSWORD)
fi
compose --profile "$COLOR" run --rm --no-deps -T "${ARGS[@]}" -v "$YLP_HOME/import:/import:ro" \
  -e MANAGEMENT_EXPOSE=health "api-$COLOR" \
  "--app.command=$COMMAND" --spring.main.web-application-type=none "$@"
