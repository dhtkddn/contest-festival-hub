#!/usr/bin/env bash
# 바로 앞 버전으로 되돌린다(배포는 성공했는데 나중에 문제가 보일 때). 쓰기: rollback.sh
# 앞 버전의 이미지로 다시 배포하는 것과 같다. DB 변경은 되돌리지 않는다(docs/runbook.md "잘못된 배포를 되돌릴 때").
source "$(dirname "$0")/lib.sh"
require_env_file
[ -f "$YLP_HOME/state/previous.env" ] || die "되돌릴 앞 버전 기록이 없습니다."
PREVIOUS_IMAGE="$(grep -E '^PREVIOUS_IMAGE=' "$YLP_HOME/state/previous.env" | cut -d= -f2-)"
[ -n "$PREVIOUS_IMAGE" ] || die "앞 버전이 없습니다(첫 배포였습니다)."
log "앞 버전으로 되돌립니다: $PREVIOUS_IMAGE"
SKIP_PULL=1 exec "$(dirname "$0")/deploy.sh" "$PREVIOUS_IMAGE"
