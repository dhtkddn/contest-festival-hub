#!/usr/bin/env bash
# 배포 스크립트가 함께 쓰는 것. 직접 실행하지 않는다(source로 읽는다).
#
# 서버의 폴더($YLP_HOME, 기본 /opt/yeollimpyo):
#   .env            비밀 값(600). deploy/compose/.env.prod.example을 복사해 채운다
#   state/          지금 어느 쪽(blue/green)이 손님을 받는지, 어떤 이미지가 떠 있는지
#   state/nginx/    Nginx가 읽는 두 파일(upstream.conf, webroot.conf)
#   web/<버전>/      이미지에서 꺼낸 웹 파일
#   letsencrypt/    인증서, certbot-www/ 인증 확인용, secrets/ 키 파일, backups/ 백업
set -euo pipefail

YLP_HOME="${YLP_HOME:-/opt/yeollimpyo}"
export YLP_HOME
SCRIPTS_DIR="$(cd "$(dirname "${BASH_SOURCE[0]}")" && pwd)"
COMPOSE_FILE_PROD="$SCRIPTS_DIR/../compose/docker-compose.prod.yml"

log() { printf '%s %s\n' "$(date '+%F %T')" "$*"; }
die() { log "오류: $*" >&2; exit 1; }

require_env_file() {
  [ -f "$YLP_HOME/.env" ] || die "$YLP_HOME/.env 가 없습니다. deploy/compose/.env.prod.example을 복사해 값을 채우세요."
  # 다른 계정이 읽을 수 있으면 멈춘다(비밀 값이 들어 있다)
  local mode
  mode="$(stat -c '%a' "$YLP_HOME/.env")"
  case "$mode" in 600|400) ;; *) die "$YLP_HOME/.env 권한이 $mode 입니다. chmod 600 으로 바꾸세요." ;; esac
}

ensure_dirs() {
  mkdir -p "$YLP_HOME"/{state/nginx,web,letsencrypt,certbot-www,secrets,backups}
  # Nginx(컨테이너 안의 다른 계정)가 읽어야 하는 곳은 umask와 상관없이 읽을 수 있게 둔다. 비밀 값이 든 곳은 닫는다
  chmod 755 "$YLP_HOME" "$YLP_HOME/state" "$YLP_HOME/state/nginx" "$YLP_HOME/web" "$YLP_HOME/certbot-www"
  chmod 700 "$YLP_HOME/backups"
  # secrets는 server-init.sh가 앱 계정(10001)이 읽을 수 있게 맞춰 둔다. 여기서는 남이 못 읽게만 한다
  chmod o-rwx "$YLP_HOME/secrets"
  [ -f "$YLP_HOME/state/images.env" ] || : > "$YLP_HOME/state/images.env"
}

# .env에서 값 하나를 읽는다(따옴표 없이 KEY=값 꼴). 값을 화면에 찍지 않도록 필요한 곳에서만 쓴다
env_value() {
  local key="$1" default="${2:-}" line
  line="$(grep -E "^${key}=" "$YLP_HOME/.env" | tail -n 1 || true)"
  if [ -z "$line" ]; then printf '%s' "$default"; return 0; fi
  local value="${line#*=}"
  value="${value%$'\r'}"                       # 윈도우에서 고친 파일의 줄 끝
  case "$value" in                              # 값을 감싼 따옴표
    \"*\") value="${value#\"}"; value="${value%\"}" ;;
    \'*\') value="${value#\'}"; value="${value%\'}" ;;
  esac
  printf '%s' "$value"
}

compose() {
  local extra=()
  # 점검용(staging)처럼 덧붙일 구성이 있으면 .env의 COMPOSE_EXTRA_FILE에 적는다
  local more
  more="$(env_value COMPOSE_EXTRA_FILE)"
  if [ -n "$more" ]; then extra=(-f "$SCRIPTS_DIR/../compose/$more"); fi
  docker compose --env-file "$YLP_HOME/.env" --env-file "$YLP_HOME/state/images.env" \
    -f "$COMPOSE_FILE_PROD" "${extra[@]}" "$@"
}

active_color() { cat "$YLP_HOME/state/active" 2>/dev/null || true; }
other_color() { if [ "$1" = "blue" ]; then echo green; else echo blue; fi; }

image_of() { grep -E "^API_IMAGE_${1^^}=" "$YLP_HOME/state/images.env" | tail -n 1 | cut -d= -f2- || true; }

set_image() {
  local color="${1^^}" image="$2" file="$YLP_HOME/state/images.env" tmp
  tmp="$(mktemp)"
  grep -vE "^API_IMAGE_${color}=" "$file" > "$tmp" || true
  echo "API_IMAGE_${color}=${image}" >> "$tmp"
  mv "$tmp" "$file"
}

# 이미지 이름에서 웹 폴더 이름으로 쓸 꼬리표를 만든다(글자·숫자·점·줄표만)
web_tag() { printf '%s' "${1##*[:@]}" | tr -c 'A-Za-z0-9._-' '_' | cut -c1-64; }

nginx_template_sum() { cat "$SCRIPTS_DIR"/../nginx/templates/* | sha256sum | cut -d' ' -f1; }

# Nginx가 가리키는 곳을 바꾼다. 설정이 틀리면 reload 하지 않는다.
# 설정 틀(templates)이 지금 떠 있는 Nginx가 읽은 것과 다르면 reload로는 반영되지 않으므로 컨테이너를 다시 만든다
# (1~2초 끊긴다. 틀과 state 파일이 함께 바뀌는 배포에서 옛 틀로 새 파일을 검사해 실패하는 일도 막는다).
point_nginx() {
  local color="$1" tag="$2" dir="$YLP_HOME/state/nginx" sum
  printf 'server api-%s:8080 resolve;\n' "$color" > "$dir/upstream.conf.new"
  printf 'root /srv/web/%s;\n' "$tag" > "$dir/webroot.conf.new"
  chmod 644 "$dir/upstream.conf.new" "$dir/webroot.conf.new"
  mv "$dir/upstream.conf.new" "$dir/upstream.conf"
  mv "$dir/webroot.conf.new" "$dir/webroot.conf"
  sum="$(nginx_template_sum)"
  if [ -z "$(compose ps --status running -q nginx 2>/dev/null)" ] \
      || [ "$(cat "$YLP_HOME/state/nginx-template.sha" 2>/dev/null || true)" != "$sum" ]; then
    # 떠 있는 Nginx를 건드리기 전에, 한 번 쓰고 버리는 컨테이너에서 새 설정이 맞는지 먼저 본다(틀리면 지금 것을 그대로 둔다)
    if ! compose run --rm --no-deps -T nginx nginx -t >/dev/null 2>&1; then
      log "새 Nginx 설정이 틀렸습니다. 떠 있는 Nginx는 그대로 둡니다."
      return 1
    fi
    log "Nginx를 새 설정으로 다시 만듭니다"
    compose up -d --force-recreate nginx >/dev/null 2>&1 || return 1
    wait_healthy nginx 60 || return 1
    echo "$sum" > "$YLP_HOME/state/nginx-template.sha"
    return 0
  fi
  compose exec -T nginx nginx -t >/dev/null 2>&1 || return 1
  compose exec -T nginx nginx -s reload
}

# 컨테이너 상태 확인이 통과할 때까지 기다린다
wait_healthy() {
  local service="$1" timeout="${2:-150}" id status waited=0
  while [ "$waited" -lt "$timeout" ]; do
    id="$(compose ps -q "$service" 2>/dev/null || true)"
    if [ -n "$id" ]; then
      status="$(docker inspect -f '{{if .State.Health}}{{.State.Health.Status}}{{else}}{{.State.Status}}{{end}}' "$id" 2>/dev/null || echo gone)"
      [ "$status" = "healthy" ] && return 0
      if [ "$status" = "exited" ] || [ "$status" = "dead" ]; then return 1; fi
      # 뜨자마자 죽기를 되풀이하면 끝까지 기다리지 않는다
      if [ "$(docker inspect -f '{{.RestartCount}}' "$id" 2>/dev/null || echo 0)" -ge 3 ]; then return 1; fi
    fi
    sleep 3; waited=$((waited + 3))
  done
  return 1
}

# 손님이 오는 길 그대로(HTTPS → Nginx → 앱) 응답을 확인한다. 서버 자신에게 도메인 이름으로 묻는다.
# 인증서 검증은 건너뛴다(첫 배포 때는 임시 인증서일 수 있다. 인증서 만료는 바깥 감시가 본다)
check_through_nginx() {
  local domain port path
  domain="$(env_value DOMAIN)"
  port="$(env_value HTTPS_PORT 443)"
  for path in "/api/v1/contests?size=1" "/"; do
    curl -fsS -k -m 10 -o /dev/null --resolve "$domain:$port:127.0.0.1" "https://$domain:$port$path" || return 1
  done
}

# 실패를 알린다. ALERT_WEBHOOK_URL(.env)이 있으면 한 줄을 보낸다(Discord·Slack 웹훅이 받는 꼴). 없으면 기록만 남긴다
notify() {
  local text="$1" url safe
  log "$text"
  url="$(env_value ALERT_WEBHOOK_URL)"
  [ -n "$url" ] || return 0
  # JSON이 깨지지 않게 역슬래시·따옴표를 바꾸고 줄바꿈 같은 제어 글자는 뺀다(오류 글에 따옴표가 들어 있다)
  safe="$(printf '%s' "$text" | tr -d '\000-\037' | sed -e 's/\\/\\\\/g' -e 's/"/\\"/g')"
  # 주소는 명령줄이 아니라 표준 입력으로 준다(프로세스 목록에 보이지 않게)
  printf 'url = "%s"\n' "$url" | curl -fsS -m 10 -H 'Content-Type: application/json' \
    -d "{\"content\":\"$safe\",\"text\":\"$safe\"}" -K - >/dev/null 2>&1 || log "알림을 보내지 못했습니다."
}
