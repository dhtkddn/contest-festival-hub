#!/usr/bin/env bash
# 새 우분투 서버(22.04 / 24.04, amd64·arm64)를 처음 한 번 준비한다. root로 실행한다.
#   쓰기: sudo bash server-init.sh [배포 계정 이름=deploy]
#
# 하는 일
#   1. 패키지 최신화, 자동 보안 업데이트 켜기
#   2. Docker(공식 저장소), age(백업 암호화), rclone(서버 밖 보관), fail2ban 설치
#   3. 배포 계정 만들기(sudo는 없지만 docker 그룹이라 서버에서 사실상 관리자다. 키를 잘 지킨다). 지금 계정의 SSH 공개 키를 복사해 준다
#   4. SSH는 키로만(비밀번호 로그인 끔. sudo로 실행했으면 root 로그인도 끔)
#   5. 방화벽: SSH, 80, 443만 받는다
#   6. 시간대를 한국으로, 메모리가 4GB 이하이고 스왑이 없으면 스왑 2GB
#   7. /opt/yeollimpyo 폴더
#
# 여러 번 돌려도 된다. 4번은 "키로 들어올 수 있는 계정"이 있는 것을 확인한 뒤에만 한다(잠기지 않게).
set -euo pipefail
[ "$(id -u)" = "0" ] || { echo "root로 실행하세요: sudo bash $0" >&2; exit 1; }
DEPLOY_USER="${1:-deploy}"
YLP_HOME="${YLP_HOME:-/opt/yeollimpyo}"
export DEBIAN_FRONTEND=noninteractive
step() { printf '\n== %s\n' "$*"; }

. /etc/os-release
[ "${ID:-}" = "ubuntu" ] || { echo "우분투가 아닙니다(${ID:-모름}). 멈춥니다." >&2; exit 1; }

step "1. 패키지 최신화와 자동 보안 업데이트"
apt-get update -q
apt-get -y -q upgrade
apt-get -y -q install unattended-upgrades ca-certificates curl gnupg age rclone fail2ban cron
cat > /etc/apt/apt.conf.d/20auto-upgrades <<'CONF'
APT::Periodic::Update-Package-Lists "1";
APT::Periodic::Unattended-Upgrade "1";
CONF

step "2. Docker"
if ! command -v docker >/dev/null 2>&1; then
  install -m 0755 -d /etc/apt/keyrings
  curl -fsSL https://download.docker.com/linux/ubuntu/gpg -o /etc/apt/keyrings/docker.asc
  chmod a+r /etc/apt/keyrings/docker.asc
  echo "deb [arch=$(dpkg --print-architecture) signed-by=/etc/apt/keyrings/docker.asc] https://download.docker.com/linux/ubuntu ${VERSION_CODENAME} stable" \
    > /etc/apt/sources.list.d/docker.list
  apt-get update -q
  apt-get -y -q install docker-ce docker-ce-cli containerd.io docker-buildx-plugin docker-compose-plugin
fi
systemctl enable --now docker

step "3. 배포 계정 ($DEPLOY_USER)"
id "$DEPLOY_USER" >/dev/null 2>&1 || adduser --disabled-password --gecos "" "$DEPLOY_USER"
usermod -aG docker "$DEPLOY_USER"
DEPLOY_HOME="$(getent passwd "$DEPLOY_USER" | cut -d: -f6)"
install -d -m 700 -o "$DEPLOY_USER" -g "$DEPLOY_USER" "$DEPLOY_HOME/.ssh"
# 지금 접속한 계정(sudo를 부른 계정)의 공개 키를 배포 계정에도 넣는다
SOURCE_HOME="$(getent passwd "${SUDO_USER:-root}" | cut -d: -f6)"
if [ -s "$SOURCE_HOME/.ssh/authorized_keys" ] && [ ! -s "$DEPLOY_HOME/.ssh/authorized_keys" ]; then
  install -m 600 -o "$DEPLOY_USER" -g "$DEPLOY_USER" "$SOURCE_HOME/.ssh/authorized_keys" "$DEPLOY_HOME/.ssh/authorized_keys"
fi

step "4. SSH는 키로만"
# root로 바로 들어오는 서버(sudo를 거치지 않고 실행한 경우)에서는 root 로그인을 막지 않는다:
# 배포 계정에는 sudo가 없어서, 막으면 관리자 권한으로 들어올 길이 없어진다. 대신 root도 키로만 들어오게 한다.
if [ -n "${SUDO_USER:-}" ] && [ "${SUDO_USER}" != "root" ]; then ROOT_LOGIN="no"; else ROOT_LOGIN="prohibit-password"; fi
if [ -s "$DEPLOY_HOME/.ssh/authorized_keys" ] || [ -s "$SOURCE_HOME/.ssh/authorized_keys" ]; then
  cat > /etc/ssh/sshd_config.d/00-yeollimpyo.conf <<CONF
PasswordAuthentication no
KbdInteractiveAuthentication no
PermitRootLogin $ROOT_LOGIN
PubkeyAuthentication yes
CONF
  sshd -t && { systemctl reload ssh 2>/dev/null || systemctl reload sshd; }
  echo "비밀번호 로그인을 껐습니다(root 로그인: $ROOT_LOGIN). 이 창을 닫기 전에 새 창에서 키로 들어와지는지 확인하세요."
else
  echo "!! 등록된 SSH 공개 키가 없어 이 단계를 건너뜁니다. 키를 등록한 뒤 다시 실행하세요." >&2
fi

step "5. 방화벽 (SSH, 80, 443)"
if [ -f /etc/iptables/rules.v4 ] && grep -q -- "-j REJECT" /etc/iptables/rules.v4; then
  # Oracle Cloud의 우분투 이미지는 iptables 규칙이 미리 들어 있고(22만 허용) ufw와 함께 쓰면 엉킨다. 그 규칙에 80, 443만 더한다.
  for port in 80 443; do
    if ! iptables -C INPUT -p tcp --dport "$port" -m state --state NEW -j ACCEPT 2>/dev/null; then
      iptables -I INPUT "$(iptables -L INPUT --line-numbers | awk '/REJECT/ {print $1; exit}')" -p tcp --dport "$port" -m state --state NEW -j ACCEPT
      RULES_CHANGED=1
    fi
  done
  # 규칙을 새로 더했을 때만 저장한다(다시 돌릴 때 Docker가 넣은 규칙까지 저장하지 않게)
  if [ "${RULES_CHANGED:-0}" = "1" ]; then netfilter-persistent save; fi
  echo "Oracle Cloud 이미지로 보고 iptables에 80, 443을 더했습니다. 콘솔의 Security List에도 80, 443 수신 규칙을 넣어야 합니다(docs/deploy.md)."
else
  apt-get -y -q install ufw
  ufw default deny incoming
  ufw default allow outgoing
  ufw allow OpenSSH
  ufw allow 80/tcp
  ufw allow 443/tcp
  ufw --force enable
fi
systemctl enable --now fail2ban

step "6. 시간대와 스왑"
# cron은 서버의 시간대로 돈다. 백업 03:30, 인증서 04:40이 한국 시각이 되게 맞춘다(앱은 스스로 Asia/Seoul을 쓴다)
timedatectl set-timezone Asia/Seoul 2>/dev/null || ln -sf /usr/share/zoneinfo/Asia/Seoul /etc/localtime
systemctl restart cron 2>/dev/null || true

MEM_MB="$(awk '/MemTotal/ {print int($2/1024)}' /proc/meminfo)"
if [ "$MEM_MB" -le 4096 ] && [ -z "$(swapon --show)" ]; then
  fallocate -l 2G /swapfile && chmod 600 /swapfile && mkswap /swapfile >/dev/null && swapon /swapfile
  grep -q '^/swapfile' /etc/fstab || echo '/swapfile none swap sw 0 0' >> /etc/fstab
  echo "스왑 2GB를 만들었습니다(메모리 ${MEM_MB}MB)."
fi

step "7. 폴더"
install -d -m 755 -o "$DEPLOY_USER" -g "$DEPLOY_USER" "$YLP_HOME"
for d in state state/nginx web letsencrypt certbot-www secrets backups import; do
  install -d -o "$DEPLOY_USER" -g "$DEPLOY_USER" "$YLP_HOME/$d"
done
chmod 700 "$YLP_HOME/backups"
# secrets: 앱은 컨테이너 안에서 10001번 계정으로 돈다. 그 계정(그룹)이 읽을 수 있고 다른 계정은 못 읽게 한다.
# setgid를 걸어 여기에 넣는 파일이 같은 그룹을 물려받게 한다(넣은 뒤 chmod 640)
chown "$DEPLOY_USER":10001 "$YLP_HOME/secrets"
chmod 2750 "$YLP_HOME/secrets"

printf '\n끝. 다음은 docs/deploy.md의 3번(값 채우기)부터입니다. 배포 계정: %s, 폴더: %s\n' "$DEPLOY_USER" "$YLP_HOME"
