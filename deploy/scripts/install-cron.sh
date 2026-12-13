#!/usr/bin/env bash
# 날마다 도는 일을 등록한다(root로 한 번). 쓰기: sudo deploy/scripts/install-cron.sh [실행할 계정=deploy]
#   03:30 DB 백업, 04:40 인증서 갱신 확인, 매시 디스크 확인(85% 넘으면 알림)
set -euo pipefail
[ "$(id -u)" = "0" ] || { echo "root로 실행하세요(sudo)." >&2; exit 1; }
RUN_AS="${1:-deploy}"
DIR="$(cd "$(dirname "$0")" && pwd)"
YLP_HOME="${YLP_HOME:-/opt/yeollimpyo}"
cat > /etc/cron.d/yeollimpyo <<CRON
# 열림표 운영 작업(deploy/scripts/install-cron.sh가 만든 파일. 직접 고치지 말고 스크립트를 다시 돌린다)
SHELL=/bin/bash
PATH=/usr/local/sbin:/usr/local/bin:/usr/sbin:/usr/bin:/sbin:/bin
YLP_HOME=$YLP_HOME
CRON_TZ=Asia/Seoul
30 3 * * * $RUN_AS $DIR/backup.sh >> $YLP_HOME/state/backup.log 2>&1
40 4 * * * $RUN_AS $DIR/renew-cert.sh >> $YLP_HOME/state/cert.log 2>&1
5 * * * * $RUN_AS $DIR/check-disk.sh >> $YLP_HOME/state/disk.log 2>&1
CRON
chmod 644 /etc/cron.d/yeollimpyo
echo "등록했습니다: /etc/cron.d/yeollimpyo"
