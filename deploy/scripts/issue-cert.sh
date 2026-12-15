#!/usr/bin/env bash
# HTTPS 인증서를 처음 받는다. 쓰기: issue-cert.sh <알림 받을 이메일>     (도메인은 .env의 DOMAIN)
#                        또는: issue-cert.sh --self-signed          (로컬·점검용. 브라우저 경고가 뜬다)
#
# Nginx는 인증서 파일이 있어야 뜬다. 그래서 (1) 임시 인증서로 Nginx를 띄우고 (2) Let's Encrypt가
# http://도메인/.well-known/acme-challenge/ 로 확인하게 한 뒤 (3) 진짜 인증서로 바꿔 reload 한다.
# 먼저 되어 있어야 하는 것: 도메인의 A 레코드가 이 서버를 가리킴, 80·443 포트가 열림. 첫 배포보다 먼저 해도 된다.
source "$(dirname "$0")/lib.sh"
require_env_file
ensure_dirs
DOMAIN="$(env_value DOMAIN)"
[ -n "$DOMAIN" ] || die ".env에 DOMAIN이 없습니다."
LIVE="$YLP_HOME/letsencrypt/live/$DOMAIN"
# WWW_REDIRECT=true면 www.도메인도 인증서에 넣는다(Nginx가 www로 온 손님을 본 주소로 넘긴다).
# 그 전에 DNS에 www 레코드도 있어야 한다. 없으면 Let's Encrypt가 확인하지 못해 발급 전체가 실패한다
WITH_WWW="$(env_value WWW_REDIRECT false)"
case "$WITH_WWW" in true|false) ;; *) die ".env의 WWW_REDIRECT는 true 또는 false여야 합니다(지금: '$WITH_WWW')." ;; esac

self_signed() {
  mkdir -p "$LIVE"
  openssl req -x509 -nodes -newkey rsa:2048 -days "${1:-30}" -subj "/CN=$DOMAIN" \
    -addext "subjectAltName=DNS:$DOMAIN,DNS:www.$DOMAIN" -keyout "$LIVE/privkey.pem" -out "$LIVE/fullchain.pem" 2>/dev/null
  chmod 600 "$LIVE/privkey.pem"
}

if [ "${1:-}" = "--self-signed" ]; then
  self_signed 365
  log "직접 만든 인증서를 넣었습니다: $LIVE"
  [ -n "$(compose ps -q nginx 2>/dev/null)" ] && compose exec -T nginx nginx -s reload
  exit 0
fi

EMAIL="${1:-}"
[ -n "$EMAIL" ] || die "쓰기: issue-cert.sh <알림 받을 이메일>  (만료 안내가 이 주소로 온다)"
# 아직 배포한 적이 없으면 Nginx가 뜰 수 있게 빈 자리를 가리키게 해 둔다(첫 배포가 진짜 값으로 바꾼다)
if [ ! -f "$YLP_HOME/state/nginx/upstream.conf" ]; then
  mkdir -p "$YLP_HOME/web/none"
  echo "server 127.0.0.1:9;" > "$YLP_HOME/state/nginx/upstream.conf"
  echo "root /srv/web/none;" > "$YLP_HOME/state/nginx/webroot.conf"
  chmod 644 "$YLP_HOME/state/nginx/"*.conf
fi

# 이미 받은 인증서가 있는지 본다. certbot이 만든 파일은 root만 읽을 수 있어 -f로는 "없다"로 보일 수 있으므로 링크 자체를 본다
if [ ! -e "$LIVE/fullchain.pem" ] && [ ! -L "$LIVE/fullchain.pem" ]; then
  log "임시 인증서로 Nginx를 띄웁니다"
  self_signed 1
  touch "$LIVE/.temporary"
fi
compose up -d nginx
wait_healthy nginx 60 || die "Nginx가 뜨지 않습니다: compose logs nginx"

if [ -f "$LIVE/.temporary" ]; then
  # certbot은 같은 이름의 폴더가 있으면 새로 만들지 못한다. 임시 것을 치운다(Nginx는 이미 읽어 둔 것으로 계속 돈다)
  rm -rf "$LIVE"
fi
NAMES=(-d "$DOMAIN")
[ "$WITH_WWW" = "true" ] && NAMES+=(-d "www.$DOMAIN")
log "Let's Encrypt에 인증서를 요청합니다: $DOMAIN$([ "$WITH_WWW" = "true" ] && echo ", www.$DOMAIN" || true)"
# --cert-name을 주면 이미 받은 인증서가 있어도 이름 목록이 달라졌을 때 같은 자리에 새로 받는다(www를 나중에 더할 때)
if ! compose --profile tools run --rm certbot certonly --webroot -w /var/www/certbot \
    --cert-name "$DOMAIN" "${NAMES[@]}" --email "$EMAIL" --agree-tos --no-eff-email --non-interactive ${CERTBOT_EXTRA_ARGS:-}; then
  # 이미 받은 진짜 인증서가 있으면(www를 더하려다 실패한 경우) 그대로 둔다
  if [ ! -e "$LIVE/fullchain.pem" ] && [ ! -L "$LIVE/fullchain.pem" ]; then self_signed 1; touch "$LIVE/.temporary"; fi
  die "인증서를 받지 못했습니다. 도메인(WWW_REDIRECT=true면 www도)이 이 서버를 가리키는지, 80 포트가 열렸는지 확인하세요."
fi
compose exec -T nginx nginx -s reload
log "끝. 갱신은 install-cron.sh가 등록한 작업이 매일 확인합니다."
