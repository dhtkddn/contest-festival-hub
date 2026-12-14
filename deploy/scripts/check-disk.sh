#!/usr/bin/env bash
# 디스크가 85% 넘게 차면 알린다(하루에 한 번만). cron이 매시 부른다.
source "$(dirname "$0")/lib.sh"
USED="$(df --output=pcent / | tail -n 1 | tr -dc '0-9')"
MARK="$YLP_HOME/state/disk-alert-$(date '+%F')"
if [ "$USED" -ge "${DISK_ALERT_PERCENT:-85}" ] && [ ! -f "$MARK" ]; then
  touch "$MARK"
  notify "열림표 서버 디스크 ${USED}% 사용 중. docs/runbook.md의 'DB가 가득 찼을 때'를 보세요."
fi
find "$YLP_HOME/state" -maxdepth 1 -name 'disk-alert-*' -mtime +7 -delete 2>/dev/null || true
