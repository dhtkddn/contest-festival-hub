#!/usr/bin/env bash
# 새 버전을 배포한다(blue/green). 쓰기: deploy.sh <이미지>   예: deploy.sh ghcr.io/dhtkddn/contest-festival-hub/api:<커밋>
#
#  1. 쉬는 쪽에 새 이미지를 띄운다(지금 손님을 받는 쪽은 그대로 둔다)
#  2. 새 쪽의 상태 확인이 통과하면 Nginx가 새 쪽을 가리키게 바꾼다
#  3. Nginx를 거쳐 실제 주소로 다시 확인한다
#  4. 통과하면 앞 버전을 내린다. 2나 3에서 실패하면 원래대로 되돌리고 새 쪽을 내린다(자동 롤백)
#
# DB 변경(Flyway)은 새 버전이 뜰 때 적용된다. 앞 버전이 함께 떠 있는 동안에도 돌아가야 하므로
# "앞 버전이 못 읽게 되는 변경"(열 삭제·이름 바꾸기)은 두 번에 나눠 배포한다(docs/deploy.md).
source "$(dirname "$0")/lib.sh"

IMAGE="${1:-}"
[ -n "$IMAGE" ] || die "쓰기: deploy.sh <이미지>"
require_env_file
ensure_dirs

exec 9> "$YLP_HOME/state/deploy.lock"
flock -n 9 || die "다른 배포가 진행 중입니다."

OLD="$(active_color)"
NEW="$(other_color "${OLD:-green}")"   # 처음이면 blue
OLD_IMAGE="$( [ -n "$OLD" ] && image_of "$OLD" || true )"
OLD_TAG="$( [ -n "$OLD_IMAGE" ] && web_tag "$OLD_IMAGE" || true )"
TAG="$(web_tag "$IMAGE")"
NEW_SLOT_BEFORE="$(image_of "$NEW")"
# 되돌릴 때 쓸 웹 폴더(기록된 앞 버전의 것). 같은 버전을 다시 배포해도 지우지 않는다
KEEP_TAG="$(web_tag "$(grep -E '^PREVIOUS_IMAGE=' "$YLP_HOME/state/previous.env" 2>/dev/null | cut -d= -f2- || true)")"
HEALTH_TIMEOUT="${DEPLOY_HEALTH_TIMEOUT:-150}"
log "배포 시작: $IMAGE → $NEW (지금: ${OLD:-없음})"

if [ "${SKIP_PULL:-0}" != "1" ]; then
  docker pull -q "$IMAGE" >/dev/null || die "이미지를 받지 못했습니다: $IMAGE"
fi

# 웹 파일을 이미지에서 꺼낸다. 같은 버전이 이미 있으면 다시 꺼내지 않는다
if [ ! -f "$YLP_HOME/web/$TAG/index.html" ]; then
  cid="$(docker create "$IMAGE")"
  rm -rf "$YLP_HOME/web/$TAG.tmp"
  docker cp "$cid:/app/web" "$YLP_HOME/web/$TAG.tmp" || { docker rm "$cid" >/dev/null; die "이미지에서 웹 파일을 꺼내지 못했습니다."; }
  docker rm "$cid" >/dev/null
  [ -f "$YLP_HOME/web/$TAG.tmp/index.html" ] || die "이미지에 웹 파일이 없습니다."
  chmod -R a+rX "$YLP_HOME/web/$TAG.tmp"
  mv "$YLP_HOME/web/$TAG.tmp" "$YLP_HOME/web/$TAG"
fi

set_image "$NEW" "$IMAGE"
compose up -d mysql redis
compose --profile "$NEW" up -d --force-recreate "api-$NEW"

SWITCHED=0
FINISHED=0
give_up() {
  local why="$1"
  trap - ERR
  # Nginx가 이미 새 쪽을 가리키고 있으면 먼저 앞 버전으로 돌린다(새 쪽을 내리기 전에)
  if [ "$SWITCHED" = "1" ] && [ -n "$OLD" ]; then
    point_nginx "$OLD" "$OLD_TAG" || log "Nginx를 앞 버전으로 돌리지 못했습니다. 손으로 확인하세요(docs/runbook.md)."
  fi
  compose --profile "$NEW" logs --tail 80 "api-$NEW" > "$YLP_HOME/state/last-failed-deploy.log" 2>&1 || true
  compose --profile "$NEW" stop -t 10 "api-$NEW" >/dev/null 2>&1 || true
  compose --profile "$NEW" rm -f "api-$NEW" >/dev/null 2>&1 || true
  if [ "$TAG" != "$OLD_TAG" ] && [ "$TAG" != "$KEEP_TAG" ]; then rm -rf "$YLP_HOME/web/$TAG"; fi
  # 쉬는 쪽의 이미지 기록을 배포 전으로 돌려 둔다(되돌리기 기록과 어긋나지 않게)
  if [ -n "$NEW_SLOT_BEFORE" ]; then set_image "$NEW" "$NEW_SLOT_BEFORE"; fi
  notify "열림표 배포 실패($why). 앞 버전(${OLD:-없음})을 그대로 씁니다. 기록: $YLP_HOME/state/last-failed-deploy.log"
  exit 1
}
# 아래에서 예상하지 못한 오류로 스크립트가 멈춰도 같은 길로 되돌린다(Nginx만 새 쪽을 가리킨 채 끝나지 않게)
trap 'if [ "$FINISHED" = "0" ]; then give_up "예상하지 못한 오류(줄 $LINENO)"; fi' ERR

log "새 버전이 준비되기를 기다립니다(최대 ${HEALTH_TIMEOUT}초)"
wait_healthy "api-$NEW" "$HEALTH_TIMEOUT" || give_up "새 버전이 뜨지 않음"

SWITCHED=1
point_nginx "$NEW" "$TAG" || give_up "Nginx 설정 오류"
# 나머지(Nginx, Prometheus, Grafana, 점검용이면 가짜 메일함)를 띄운다. 이미 떠 있으면 그대로 둔다
compose up -d
wait_healthy nginx 60 || give_up "Nginx가 뜨지 않음"

check_through_nginx || give_up "바꾼 뒤 확인 실패"
FINISHED=1
trap - ERR

echo "$NEW" > "$YLP_HOME/state/active"
# 같은 버전을 다시 배포한 것이면 "앞 버전" 기록을 그대로 둔다(되돌릴 곳을 잃지 않게)
if [ "$IMAGE" != "$OLD_IMAGE" ]; then
  { echo "PREVIOUS_COLOR=${OLD}"; echo "PREVIOUS_IMAGE=${OLD_IMAGE}"; } > "$YLP_HOME/state/previous.env"
  KEEP_TAG="$OLD_TAG"
fi
printf '%s %s %s\n' "$(date '+%F %T')" "$NEW" "$IMAGE" >> "$YLP_HOME/state/deploy-history.log"

if [ -n "$OLD" ]; then
  log "앞 버전($OLD)을 내립니다(진행 중인 요청을 마칠 시간 30초)"
  compose --profile "$OLD" stop -t 30 "api-$OLD" >/dev/null
fi

# 웹 폴더는 지금 것과 되돌릴 때 쓸 것만 둔다(되돌릴 때 필요하다). 날짜로 고르지 않는다: 꺼낸 파일의 날짜는 이미지 안의 것이라 믿을 수 없다
for dir in "$YLP_HOME"/web/*/; do
  name="$(basename "$dir")"
  if [ "$name" != "$TAG" ] && [ "$name" != "$OLD_TAG" ] && [ "$name" != "$KEEP_TAG" ]; then rm -rf "$dir"; fi
done
# 정리한 뒤에도 손님이 오는 길이 멀쩡한지 한 번 더 본다
check_through_nginx || notify "열림표 배포 뒤 확인 실패. 지금 바로 화면을 확인하세요(docs/runbook.md)."
docker image prune -f >/dev/null 2>&1 || true
log "배포 끝: $NEW 가 손님을 받습니다($IMAGE)"
