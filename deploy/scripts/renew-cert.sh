#!/usr/bin/env bash
# 인증서를 갱신한다(만료 30일 전부터 실제로 바뀐다). cron이 매일 부른다. 손으로 불러도 된다.
source "$(dirname "$0")/lib.sh"
require_env_file
compose --profile tools run --rm certbot renew --webroot -w /var/www/certbot --quiet \
  || { notify "열림표 인증서 갱신 실패. docs/runbook.md의 '인증서가 만료됐을 때'를 보세요."; exit 1; }
compose exec -T nginx nginx -s reload
log "인증서 확인 끝"
