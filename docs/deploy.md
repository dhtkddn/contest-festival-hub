# 배포 문서

처음 보는 사람이 이 문서만 따라 해서 서버에 올릴 수 있게 쓴다. 구조와 이유는 `decisions/0026-deploy-blue-green.md`, 장애가 났을 때는 `runbook.md`.

**확인한 범위**: 아래 절차의 스크립트는 이 저장소의 작업 환경에서 점검용 구성(staging, 도메인 `localhost`, 직접 만든 인증서)으로 실제로 돌려 봤다. 2026-12-15에 실제 서버(Oracle Cloud, Ubuntu 24.04 arm64)에서 처음 설정, Let's Encrypt 발급, GitHub Actions 배포, 초기 데이터, 관리자 만들기, 백업을 한 번씩 돌렸다. 갱신·복구 연습·rclone 등은 실제 서버에서 아직이다. 돌려 본 것과 못 돌려 본 것은 맨 아래 표에 있다.

## 한눈에

```
손님 ── 443 ──> Nginx ──┬─ 정적 파일(/srv/web/<버전>)
                        └─ /api, 상세 주소 ──> API (blue 또는 green) ──> MySQL, Redis
GitHub Actions ── 이미지 ──> GHCR ── 서버가 받음 ── deploy.sh ── 쉬는 쪽에 띄움 → 확인 → 교체
Prometheus ──> Grafana (SSH 터널로만 본다)     cron: 백업 03:30, 인증서 04:40, 디스크 매시
```

- 이미지 하나에 API와 웹이 함께 들어 있다(한 이미지 = 한 버전).
- 밖으로 여는 포트는 80, 443, SSH뿐이다.
- 서버의 폴더는 `/opt/yeollimpyo`. 비밀 값은 `/opt/yeollimpyo/.env` 한 곳에만 둔다(저장소에 없다).

| 폴더 | 내용 |
|---|---|
| `/opt/yeollimpyo/repo` | 이 저장소(스크립트와 Compose 파일을 여기서 읽는다) |
| `/opt/yeollimpyo/.env` | 비밀 값. 권한 600 |
| `/opt/yeollimpyo/state` | 지금 손님을 받는 쪽(`active`), 배포 기록(`deploy-history.log`), 실패 기록 |
| `/opt/yeollimpyo/web/<버전>` | 이미지에서 꺼낸 웹 파일 |
| `/opt/yeollimpyo/backups` | 암호화한 DB 백업(최근 14개) |
| `/opt/yeollimpyo/secrets` | Firebase 키 파일 등 |
| `/opt/yeollimpyo/import` | 서버 명령으로 넣을 CSV |

## 준비물

- 우분투 22.04 또는 24.04 서버(amd64, arm64 모두 됨). 메모리 4GB 이상. 기준은 Oracle Cloud A1(2 OCPU, 12GB). 대안은 `USER_TODO.md`.
- 도메인 하나. A 레코드가 서버의 공인 IP를 가리키게 한다.
- 내 컴퓨터의 SSH 키(없으면 `ssh-keygen -t ed25519`).

## 1. 서버에 처음 들어가서

```bash
# 내 컴퓨터에서 (Oracle Cloud의 기본 계정은 ubuntu)
ssh ubuntu@<서버 IP>

# 서버에서
sudo apt-get update && sudo apt-get install -y git
sudo install -d -o "$USER" /opt/yeollimpyo
git clone https://github.com/dhtkddn/contest-festival-hub.git /opt/yeollimpyo/repo
sudo bash /opt/yeollimpyo/repo/deploy/scripts/server-init.sh deploy
sudo chown -R deploy:deploy /opt/yeollimpyo/repo
```

`server-init.sh`가 하는 일: 패키지 최신화와 자동 보안 업데이트, Docker·age·rclone·fail2ban 설치, 배포 계정 `deploy` 만들기(지금 계정의 SSH 공개 키를 복사), SSH를 키로만(비밀번호 로그인 끔), 방화벽(SSH, 80, 443만), 시간대를 서울로, 작은 서버면 스왑 2GB, 폴더 만들기.

root 로그인은 이렇게 다룬다. `ubuntu` 같은 일반 계정에서 `sudo`로 돌렸으면 root 로그인을 끈다. root로 바로 들어가는 서버(일부 호스팅)에서 돌렸으면 끄지 않고 키로만 들어오게 둔다. 끄면 관리할 계정이 하나도 남지 않기 때문이다.

`deploy` 계정에는 **sudo 권한을 주지 않는다**(Docker만 쓴다). 그래서 이 문서에서 `sudo`가 붙은 명령은 모두 처음 계정(`ubuntu`)에서 돌린다.

**이 창을 닫기 전에** 새 창에서 `ssh deploy@<서버 IP>`가 되는지 확인한다. 안 되면 닫지 말고 원인을 찾는다.

Oracle Cloud라면 콘솔에서도 열어야 한다: Networking > Virtual Cloud Networks > (내 VCN) > Security Lists > Default > Add Ingress Rules 에서 원본 `0.0.0.0/0`, TCP, 대상 포트 80과 443을 각각 더한다.

이제부터는 `deploy` 계정으로 한다(`sudo`가 붙은 6번만 `ubuntu` 계정).

```bash
ssh deploy@<서버 IP>
```

## 2. 백업 암호화 키 만들기 (내 컴퓨터에서)

백업은 공개 키로 잠그고, 푸는 키는 서버에 두지 않는다. 서버가 털려도 백업을 읽을 수 없다.

```bash
# 내 컴퓨터에서 (age 설치: macOS는 brew install age, 윈도우는 winget install FiloSottile.age)
age-keygen -o yeollimpyo-backup.key
# "Public key: age1..." 줄의 값을 복사해 둔다. 파일은 안전한 곳 두 군데에 보관한다. 잃으면 백업을 풀 수 없다.
```

## 3. 값 채우기

```bash
cp /opt/yeollimpyo/repo/deploy/compose/.env.prod.example /opt/yeollimpyo/.env
chmod 600 /opt/yeollimpyo/.env
nano /opt/yeollimpyo/.env
```

꼭 채울 것: `DOMAIN`, `DB_PASSWORD`, `DB_ROOT_PASSWORD`, `AUTH_JWT_SECRET`, `GRAFANA_ADMIN_PASSWORD`, `BACKUP_AGE_RECIPIENT`(2번의 공개 키). 비밀 값은 `openssl rand -base64 48`로 만든다. 나머지 칸의 뜻은 파일 안에 적혀 있다.

## 4. HTTPS 인증서

```bash
cd /opt/yeollimpyo/repo
deploy/scripts/issue-cert.sh <만료 안내를 받을 내 이메일>
```

`www.도메인`으로 들어온 손님도 받으려면 먼저 DNS에 `www` A 레코드를 넣고 `.env`에 `WWW_REDIRECT=true`를 적은 뒤 위 명령을 돌린다. 인증서에 두 이름이 같이 들어가고, Nginx가 `www`로 온 요청을 본 주소로 넘긴다(301). 나중에 켜도 된다: 값을 바꾸고 같은 명령을 다시 돌리면 같은 자리에 새로 받는다. `www` 레코드 없이 켜면 발급 전체가 실패한다. 넘기는 동작은 로컬 Nginx에서 확인했고, `www`를 넣은 실제 발급은 안 돌려 봤다.

임시 인증서로 Nginx를 띄운 뒤 Let's Encrypt에서 진짜 인증서를 받아 바꾼다. 실패하면 도메인의 A 레코드와 80 포트를 확인하고 다시 돌린다(실패해도 임시 인증서로 Nginx는 떠 있다). 갱신은 6번의 cron이 매일 확인한다(만료 30일 전부터 실제로 바뀐다).

## 5. 첫 배포

9번의 1~4를 먼저 한 뒤 GitHub의 Actions > Deploy > Run workflow를 누르면 이미지를 만들어 올리고 이 서버에 배포까지 한다. 손으로 하려면(이미지 주소는 저장소의 Packages에서 본다):

```bash
deploy/scripts/deploy.sh ghcr.io/dhtkddn/contest-festival-hub/api:<커밋 SHA>
```

"배포 끝: blue 가 손님을 받습니다"가 나오면 브라우저에서 `https://<도메인>`을 열어 본다.

## 6. 날마다 도는 일 등록

```bash
# ubuntu 계정에서 (deploy 계정에는 sudo가 없다)
sudo /opt/yeollimpyo/repo/deploy/scripts/install-cron.sh deploy
```

03:30 DB 백업, 04:40 인증서 갱신 확인, 매시 디스크 확인(85% 넘으면 알림). 시각은 서버 시간대를 따른다(`server-init.sh`가 서울로 맞춘다. `timedatectl`로 확인). 기록은 `/opt/yeollimpyo/state/*.log`.

### 푸시 알림 키를 둘 때 (7단계의 Firebase 서비스 계정 키)

앱 서버는 컨테이너 안에서 번호 10001인 계정으로 돈다. 키 파일을 그 계정이 읽을 수 있어야 한다. `secrets` 폴더는 `server-init.sh`가 묶음(group) 10001로 만들어 두므로 파일 권한만 맞추면 된다.

```bash
# deploy 계정에서. 파일을 /opt/yeollimpyo/secrets/fcm.json 으로 옮긴 뒤
chmod 640 /opt/yeollimpyo/secrets/fcm.json
ls -ln /opt/yeollimpyo/secrets      # 묶음 칸이 10001이면 된다
nano /opt/yeollimpyo/.env           # FCM_CREDENTIALS_FILE=/run/secrets/ylp/fcm.json
```

### 배포가 아침 알림 시각과 겹쳤을 때

찜 알림은 09:00에 한 번 돈다. 그 순간에 배포나 다시 시작이 겹쳐 일이 중간에 끊기면 그날 알림이 빠질 수 있다. 중간에 오류로 끝난 일은 잠금을 풀어 두므로 손으로 다시 돌리면 된다(이미 보낸 것은 다시 보내지 않는다).

```bash
deploy/scripts/app-command.sh send-notifications
```

되도록 09:00 앞뒤 10분에는 배포하지 않는다.

## 7. 백업을 서버 밖에도 두기

무료 저장소 가운데 하나를 고른다(2026-12-13 공식 페이지 확인).

| 저장소 | 무료 범위 | 비고 |
|---|---|---|
| Cloudflare R2 | 10GB, 내보내기 요금 없음 | 카드 등록이 필요하다고 알려짐(미확인) |
| Backblaze B2 | 처음 10GB | |
| Oracle Object Storage | 20GB(Always Free) | 서버와 같은 회사라 계정이 막히면 함께 못 쓴다 |

```bash
rclone config          # 물음에 따라 저장소 하나를 등록한다(이름 예: r2). 키는 ~/.config/rclone/rclone.conf 에만 남는다
nano /opt/yeollimpyo/.env   # BACKUP_RCLONE_REMOTE=r2:yeollimpyo-backup
deploy/scripts/backup.sh    # 손으로 한 번 돌려 올라가는지 본다
```

복구는 **분기에 한 번** 실제로 해 본다: `runbook.md`의 "복구 연습". 처음 한 기록은 `backup-restore-record.md`.

## 8. 데이터와 관리자

```bash
# 초기 데이터(분야, 공모전 12건, 축제 14건)
cp -r /opt/yeollimpyo/repo/data/initial /opt/yeollimpyo/import/
deploy/scripts/app-command.sh import-initial --app.import.dir=/import/initial

# 공공데이터 축제 CSV(USER_TODO U4). 그 무렵 새로 내려받은 파일을 /opt/yeollimpyo/import/ 에 올린 뒤
deploy/scripts/app-command.sh import-festivals --app.import.file=/import/<파일 이름>.csv

# 관리자 계정(USER_TODO U16). 비밀번호는 물어볼 때 입력한다. 화면에 한 번 나오는 값을 인증 앱에 넣는다
deploy/scripts/app-command.sh create-admin --app.admin.email=<내 이메일>
```

견본 데이터 명령(`generate-samples`, `generate-loadtest`)은 운영(`APP_ENVIRONMENT=prod`)에서 거부된다.

## 9. 자동 배포 (GitHub Actions)

`main`의 CI가 통과하면 `.github/workflows/deploy.yml`이 이미지를 만들어 GHCR에 올리고 서버에서 `deploy.sh`를 돌린다. 아래를 넣기 전에는 아무 일도 하지 않는다.

1. 배포 전용 SSH 키를 만든다(내 컴퓨터): `ssh-keygen -t ed25519 -f yeollimpyo-deploy -N ""`. 공개 키(`.pub`)를 서버의 `/home/deploy/.ssh/authorized_keys`에 한 줄 더한다.
2. 서버 지문을 받는다(내 컴퓨터): `ssh-keyscan -t ed25519 <서버 IP>`. 나온 줄이 서버에서 `ssh-keygen -lf /etc/ssh/ssh_host_ed25519_key.pub`로 본 지문과 같은 키인지 확인한다.
3. 저장소 Settings > Secrets and variables > Actions
   - Secrets: `DEPLOY_HOST`(서버 IP), `DEPLOY_USER`(`deploy`), `DEPLOY_SSH_KEY`(1의 비밀 키 파일 내용 전체), `DEPLOY_KNOWN_HOSTS`(2에서 나온 줄)
   - Variables: `DEPLOY_ENABLED`=`true`, `KAKAO_MAP_KEY`(카카오맵 JavaScript 키. 브라우저에 그대로 실리는 값이라 Variables에 둔다)
4. 첫 이미지가 올라가면 저장소의 Packages > api > Package settings에서 공개 범위를 Public으로 바꾼다(서버가 로그인 없이 받게). 이미지에는 비밀 값이 없다. 비공개로 두려면 서버에서 `docker login ghcr.io`를 읽기 전용 토큰으로 한 번 한다.
5. Actions 탭에서 Deploy를 "Run workflow"로 한 번 돌려 본다.

카카오 개발자 콘솔의 JavaScript SDK 도메인에 `https://<도메인>`을 더한다(USER_TODO U5).

## 10. 감시

- **서버가 죽으면 알림**: UptimeRobot 무료(모니터 50개, 5분 간격, 2026-12-13 공식 페이지 확인)에 `https://<도메인>/api/v1/ping`을 등록하고 알림을 이메일과 휴대폰 앱으로 받는다. 서버 밖에서 봐야 서버가 통째로 죽은 것을 알 수 있다.
- **백업이 안 돌면 알림**: healthchecks.io에 하루 주기 확인을 하나 만들고 주소를 `.env`의 `BACKUP_PING_URL`에 넣는다.
- **배포·백업 실패, 디스크 부족**: `.env`의 `ALERT_WEBHOOK_URL`(Discord 또는 Slack 웹훅)로 한 줄이 간다. 배포 실패는 GitHub가 보내는 워크플로 실패 메일로도 온다.
- **오류**: Sentry 프로젝트(Spring Boot)를 만들고 DSN을 `.env`의 `SENTRY_DSN`에 넣은 뒤 다시 배포한다. 요청자 주소·쿠키·회원 정보는 보내지 않게 해 두었다.
- **Grafana**: 밖에 열지 않는다. 내 컴퓨터에서 `ssh -L 3000:127.0.0.1:3000 deploy@<서버 IP>`를 켜 두고 `http://localhost:3000`(계정 `admin`, 비밀번호는 `.env`의 값). "열림표 운영" 대시보드에 요청 수, 응답 시간, 오류율, JVM, DB 연결, 캐시 적중률이 있다.
- **운영 수치**: 관리자 화면 `/admin`의 현황(방문자, 가입자, 찜, 알림 발송과 눌러 들어온 수, 의견 처리 상태별 수, 들어온 곳).

## 평소에 쓰는 명령

```bash
cd /opt/yeollimpyo/repo
cat /opt/yeollimpyo/state/active                 # 지금 손님을 받는 쪽
tail /opt/yeollimpyo/state/deploy-history.log    # 배포 기록
deploy/scripts/rollback.sh                       # 바로 앞 버전으로 되돌리기
deploy/scripts/backup.sh                         # 지금 백업
docker ps                                        # 떠 있는 것
docker logs --tail 100 yeollimpyo-api-$(cat /opt/yeollimpyo/state/active)-1
```

## DB를 바꾸는 배포에서 지킬 것

새 버전이 뜰 때 Flyway가 DB를 바꾼다. 그 순간 앞 버전도 함께 떠 있고, 배포가 실패하면 앞 버전이 계속 돈다. 그래서 **앞 버전이 못 읽게 되는 변경은 한 번에 하지 않는다.**

- 열·테이블을 더하는 것은 그대로 해도 된다(NOT NULL 열은 기본값과 함께).
- 열을 지우거나 이름을 바꿀 때는 두 번에 나눈다: (1) 새 열을 더하고 코드가 둘 다 쓰게 한다 → 배포 → (2) 옛 열을 지운다 → 배포.
- `rollback.sh`는 코드만 되돌린다. DB는 되돌리지 않는다. DB를 되돌려야 하면 백업에서 복구한다(`runbook.md`).

## 점검용 환경(staging)

같은 Compose를 값만 바꿔 띄운다. 운영과 섞이지 않게 `YLP_HOME`과 이름, 포트를 따로 준다.

```bash
export YLP_HOME=/opt/yeollimpyo-staging
mkdir -p $YLP_HOME && cp deploy/compose/.env.prod.example $YLP_HOME/.env && chmod 600 $YLP_HOME/.env
# .env 에 더할 것: COMPOSE_PROJECT_NAME=ylp-staging, COMPOSE_EXTRA_FILE=docker-compose.staging.yml,
#   APP_ENVIRONMENT=staging, DOMAIN=localhost, HTTP_PORT=18080, HTTPS_PORT=18443, PUBLIC_PORT_SUFFIX=:18443,
#   GRAFANA_PORT=13000, MAILPIT_PORT=18025, MAIL_HOST=mailpit, MAIL_PORT=1025, MAIL_SMTP_AUTH=false, MAIL_SMTP_STARTTLS=false
deploy/scripts/issue-cert.sh --self-signed
deploy/scripts/deploy.sh <이미지>
```

이미지를 내 컴퓨터에서 만들 때: `docker buildx build -t yeollimpyo-api:dev --load .` 뒤 `SKIP_PULL=1 deploy/scripts/deploy.sh yeollimpyo-api:dev`.

## 돌려 본 것과 못 돌려 본 것

| 항목 | 상태 |
|---|---|
| 이미지 만들기(이미 만든 jar와 웹 파일을 끼워서) | 돌려 봄 |
| 이미지 만들기(Dockerfile 안에서 처음부터) | CI의 `image (docker build)` 작업이 확인. 처음에는 실패했다(웹 타입 검사가 읽는 `shared/` 폴더를 이미지 재료에서 빼 놓음). 작업 환경에서는 이 길을 돌릴 수 없어 CI가 잡았다 |
| 첫 배포, blue → green 교체, 같은 버전 다시 배포 | 돌려 봄(staging). 교체하는 동안 0.1초마다 부른 요청 실패 0(처음 276건, 리뷰 뒤 고친 스크립트로 다시 352건) |
| 실패 때 자동 되돌리기: 뜨자마자 죽는 이미지, 끝내 준비되지 않는 이미지, 바꾼 뒤 확인 실패 | 돌려 봄. 세 경우 모두 앞 버전이 계속 응답(요청 1,716건 실패 0) |
| `rollback.sh` | 돌려 봄(되돌리는 동안에도 요청 304건 실패 0) |
| 같은 버전을 다시 배포해도 되돌릴 버전이 남는지 | 돌려 봄 |
| 앱 서버의 주소가 바뀌어도(다시 시작) Nginx가 따라가는지, 앱 서버가 없어도 Nginx가 뜨는지 | 돌려 봄. 주소가 바뀐 뒤 6초 안에 200, 앱 서버 없이 화면 200·API 502, 돌아오면 200 |
| 틀린 Nginx 설정이 들어왔을 때 | 돌려 봄. 미리 검사해 거절하고 떠 있는 Nginx는 그대로 |
| 백업 → 확인용 DB로 복구 → 운영 DB로 복구, 틀린 키 거절 | 돌려 봄(`backup-restore-record.md`). 운영 DB로 복구할 때는 먼저 지금 것을 백업하고, 틀린 키면 아무것도 건드리지 않는 것까지 |
| 서버 명령(`import-initial`, `generate-samples`) | 돌려 봄. 6단계에는 `create-admin`을 로컬 실행으로만 확인했고, 그 뒤 실제 서버에서 `app-command.sh`로 `import-initial`과 `create-admin`을 돌림(2026-12-15. 관리자 두 단계 로그인까지 됨) |
| Nginx: HTTPS, 보안 헤더, 80 → 443, 모르는 이름 거절, `/actuator` 차단, 공유 미리보기, 속인 `X-Forwarded-For` 무시 | 돌려 봄. 실제 브라우저로 화면 9개, 콘솔 오류 0 |
| Prometheus 수집, Grafana 대시보드의 식 16개 | 돌려 봄(값이 나옴). 5xx·429 비율은 그런 요청이 없어 값 없음 |
| Redis `maxmemory`, `volatile-ttl` | 설정 적용 확인. 가득 채워 보지는 않음 |
| `server-init.sh` | 우분투 24.04 컨테이너에서 systemctl·ufw·docker 설치를 흉내로 바꿔 돌려 봄. 실제 서버(Oracle Cloud)에서 돌려 봄(2026-12-15. Oracle 분기, 끝까지 감. `deploy` 계정 SSH와 `docker ps` 확인) |
| Let's Encrypt 발급·갱신 | 발급은 실제 서버에서 돌려 봄(2026-12-15. 본 주소 + www, `WWW_REDIRECT=true`). **갱신(`renew-cert.sh`)은 안 돌려 봄** |
| GitHub Actions `deploy.yml`(GHCR 올리기, arm64 이미지, SSH 배포) | 돌려 봄(2026-12-15, main `3f058c1`. 두 작업 성공, 서버가 이미지를 받음. 9번의 4(패키지 공개 범위)는 따로 하지 않았는데 받아졌다. 패키지의 지금 공개 범위는 확인하지 못했다) |
| `install-cron.sh`, `check-disk.sh`, rclone 올리기 | `install-cron.sh`는 사용자가 실제 서버에서 돌렸다고 함(출력은 확인 못 함). 나머지는 **안 돌려 봄** |
| 실제 서버의 `backup.sh` | 돌려 봄(2026-12-15. 암호화한 파일 1개). 서버의 age 1.1.1은 `age1pq1…` 키를 못 써서 `age-keygen -pq=false`로 만든 키를 넣음. **실제 서버에서 복구는 안 해 봄** |
| 웹훅 알림 | 작업 환경 안의 받는 쪽으로 글이 깨지지 않고 가는 것만 확인(따옴표·역슬래시 포함). **실제 Discord·Slack 주소로는 안 보내 봄** |
| 푸시 키 파일을 컨테이너 계정(10001)이 읽는지 | **안 돌려 봄**(권한 설정만 흉내 환경에서 확인) |
| 카카오맵이 CSP 아래에서 뜨는지 | **안 돌려 봄**(이 환경에서 카카오에 닿지 못함) |
| Sentry로 실제 오류가 가는지 | **안 돌려 봄**(DSN 없음). DSN 없이 뜨는 것만 확인 |
