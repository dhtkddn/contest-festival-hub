# 장애 대응 문서

문제가 생겼을 때 위에서부터 따라 한다. 명령은 모두 서버에서 `deploy` 계정으로, `/opt/yeollimpyo/repo`에서 돌린다. 구성은 `deploy.md`.

끝나면 `ops-log.md`에 날짜, 무슨 일이 있었는지, 무엇을 했는지 적는다. 숨기지 않는다.

## 먼저 볼 것 (1분)

```bash
docker ps --format 'table {{.Names}}\t{{.Status}}'      # 무엇이 떠 있나. (healthy)가 아닌 것을 찾는다
cat /opt/yeollimpyo/state/active                        # 손님을 받는 쪽(blue/green)
tail -n 5 /opt/yeollimpyo/state/deploy-history.log      # 최근 배포
df -h / && free -m                                      # 디스크와 메모리
curl -sS -o /dev/null -w '%{http_code}\n' https://<도메인>/api/v1/ping
```

| 보이는 것 | 갈 곳 |
|---|---|
| 접속 자체가 안 된다(SSH도 안 됨) | 1. 서버가 죽었을 때 |
| 사이트는 뜨는데 목록이 안 나온다, 502·504 | 2. API가 죽었을 때 |
| 디스크 90% 이상, DB 오류에 "No space left" | 3. DB가 가득 찼을 때 |
| 브라우저가 "연결이 비공개로 설정되어 있지 않습니다" | 4. 인증서가 만료됐을 때 |
| 배포 뒤부터 이상하다 | 5. 잘못된 배포를 되돌릴 때 |
| 데이터를 잘못 지웠다, DB가 깨졌다 | 6. 백업에서 복구할 때 |
| 지도만 안 뜬다 | 7. 그 밖 |

## 1. 서버가 죽었을 때

알림: UptimeRobot이 "down" 메일·푸시를 보낸다.

1. 클라우드 콘솔에서 인스턴스 상태를 본다. 멈춰 있으면 Start, 떠 있는데 응답이 없으면 Reboot.
2. 다시 뜨면 Docker가 컨테이너를 스스로 올린다(`restart: unless-stopped`). 2~3분 기다린 뒤 "먼저 볼 것"을 한다.
3. API만 안 올라왔으면 지금 버전을 다시 배포한다: `deploy/scripts/deploy.sh "$(tail -n 1 /opt/yeollimpyo/state/deploy-history.log | awk '{print $4}')"`
4. 인스턴스가 사라졌거나 다시 만들 수 없으면(Oracle 무료 인스턴스는 7일 동안 CPU·네트워크·메모리가 모두 20% 아래면 회수될 수 있다고 공식 문서에 있다) 새 서버에 `deploy.md` 1~6번을 하고, 6번 절차로 백업을 넣는다. 도메인의 A 레코드를 새 IP로 바꾼다.

걸리는 시간 어림: 재시작 5분, 새 서버 1~2시간. 새 서버로 옮기는 것은 **실제로 해 보지 않았다**.

## 2. API가 죽었을 때

```bash
COLOR=$(cat /opt/yeollimpyo/state/active)
docker logs --tail 200 yeollimpyo-api-$COLOR-1          # 왜 죽었나
docker inspect -f '{{.State.OOMKilled}} {{.RestartCount}}' yeollimpyo-api-$COLOR-1
```

- `OOMKilled`가 true: 메모리가 모자랐다. `.env`의 `API_MEM_LIMIT`를 올리고(예: `1536m`) 다시 배포. Grafana의 "JVM 메모리"에서 언제부터 찼는지 본다.
- 로그에 DB 연결 실패: `docker ps`에서 mysql이 healthy인지 본다. 아니면 `docker logs --tail 100 yeollimpyo-mysql-1`. 디스크가 찼으면 3번.
- 로그에 Redis 연결 실패: 목록은 DB에서 읽어 계속 나오지만(ADR-0025) 로그인 토큰 재발급과 횟수 제한이 안 된다. `docker restart yeollimpyo-redis-1`.
- 원인을 모르겠으면 우선 다시 띄운다: `docker restart yeollimpyo-api-$COLOR-1`. 30초쯤 뒤 `/api/v1/ping`을 확인한다. 로그는 지우지 말고 `ops-log.md`에 붙인다.
- 배포 직후라면 5번.

## 3. DB가 가득 찼을 때 (디스크)

알림: 디스크 85%에서 웹훅 한 번(`check-disk.sh`).

```bash
df -h /
docker system df                                         # 이미지·컨테이너·볼륨이 쓰는 양
docker system df -v | sed -n '/VOLUME NAME/,$p'           # 어느 볼륨이 큰가(deploy 계정에는 sudo가 없다)
```

1. 안 쓰는 이미지를 지운다(가장 안전하고 효과가 크다): `docker image prune -a -f --filter "until=72h"`. 지금 떠 있는 이미지는 지워지지 않는다. 바로 앞 버전 이미지가 지워지면 `rollback.sh`가 다시 받아야 하므로, 되돌릴 일이 있을 것 같으면 먼저 되돌린다.
2. 오래된 백업: `/opt/yeollimpyo/backups`는 14개만 남게 되어 있다. 서버 밖에 올라간 것을 확인했으면 더 지워도 된다.
3. 사용 기록이 큰 경우(표 `usage_event`): 90일 지난 것을 지운다. **지우기 전에 `deploy/scripts/backup.sh`를 한 번 돌린다.**
   ```bash
   docker exec -i yeollimpyo-mysql-1 sh -c 'mysql -uroot -p"$MYSQL_ROOT_PASSWORD" yeollimpyo' <<'SQL'
   SELECT table_name, ROUND((data_length + index_length) / 1024 / 1024) AS mb FROM information_schema.tables
    WHERE table_schema = 'yeollimpyo' ORDER BY mb DESC LIMIT 5;
   DELETE FROM usage_event WHERE at < NOW() - INTERVAL 90 DAY LIMIT 100000;
   SQL
   ```
4. Prometheus가 큰 경우: `.env`에 `PROMETHEUS_RETENTION=7d`를 넣고 지금 버전을 다시 배포한다(1번의 3과 같은 명령. 바뀐 값으로 Prometheus가 다시 만들어진다).
5. MySQL이 "디스크가 찼다"며 멈췄다면 위에서 자리를 만든 뒤 `docker restart yeollimpyo-mysql-1`. 다시 뜬 뒤 6번의 확인용 복구로 최근 백업이 멀쩡한지도 본다.

## 4. 인증서가 만료됐을 때

갱신은 매일 04:40에 확인한다. 실패하면 웹훅 알림이 오고 `/opt/yeollimpyo/state/cert.log`에 남는다. Let's Encrypt 인증서는 90일짜리라 갱신이 30일쯤 계속 실패해야 만료된다.

```bash
tail -n 30 /opt/yeollimpyo/state/cert.log
deploy/scripts/renew-cert.sh                 # 손으로 갱신
```

- "connection refused"나 "unauthorized": 80 포트가 밖에서 닿는지(방화벽, Oracle Security List), 도메인의 A 레코드가 이 서버인지 본다. 확인: 내 컴퓨터에서 `curl -I http://<도메인>/.well-known/acme-challenge/x`가 404를 주면 길은 열려 있다(파일이 없어서 404일 뿐).
- 그래도 안 되면 새로 받는다: `docker run --rm -v /opt/yeollimpyo/letsencrypt:/etc/letsencrypt certbot/certbot:v5.11.0 delete --cert-name <도메인> --non-interactive` 뒤 `deploy/scripts/issue-cert.sh <이메일>`(인증서 폴더는 root 것이라 컨테이너로 지운다. 이 명령은 안 돌려 봤다). 같은 도메인은 일주일에 받을 수 있는 횟수가 정해져 있으니 되풀이하지 않는다.
- 급하면(만료돼 손님이 경고를 보는 중) 발급이 될 때까지는 방법이 없다. 직접 만든 인증서는 똑같이 경고가 뜬다.

## 5. 잘못된 배포를 되돌릴 때

배포가 **스스로 실패**했으면 이미 앞 버전이 돌고 있다. `/opt/yeollimpyo/state/last-failed-deploy.log`에 새 버전의 마지막 로그가 있다. 할 일은 원인을 고쳐 다시 배포하는 것뿐이다.

배포는 **성공했는데** 나중에 문제가 보이면:

```bash
deploy/scripts/rollback.sh        # 바로 앞 버전으로. 1분쯤 걸린다
```

- 되돌린 뒤 GitHub에서 문제의 커밋을 되돌리는 PR을 올린다(그러지 않으면 다음 배포가 같은 문제를 다시 올린다). 그 전까지 `DEPLOY_ENABLED`를 `false`로 바꿔 둔다.
- `rollback.sh`는 **코드만** 되돌린다. 새 버전이 DB를 바꿨다면(Flyway) 그 변경은 남는다. 그래서 DB 변경은 앞 버전이 견디게 만든다(`deploy.md`의 "DB를 바꾸는 배포에서 지킬 것"). 견디지 못하는 변경이 이미 들어갔다면 6번으로 배포 전 백업을 넣는다(그 사이의 가입·찜은 사라진다).
- 두 번 이상 앞으로 가야 하면: `tail /opt/yeollimpyo/state/deploy-history.log`에서 이미지 주소를 골라 `deploy/scripts/deploy.sh <이미지>`.

## 6. 백업에서 복구할 때

백업 파일: 서버의 `/opt/yeollimpyo/backups/ylp-<날짜>.sql.gz.age`, 서버 밖 저장소에 30일치.

```bash
# 내 컴퓨터에서: 푸는 키를 서버로 잠깐 올린다
scp yeollimpyo-backup.key deploy@<서버 IP>:/tmp/restore.key

# 서버에서
rclone copy <설정이름>:<버킷>/ylp-<날짜>.sql.gz.age /opt/yeollimpyo/backups/     # 서버 밖 것을 쓸 때만
deploy/scripts/restore.sh /opt/yeollimpyo/backups/ylp-<날짜>.sql.gz.age /tmp/restore.key
#   → 확인용 DB(yeollimpyo_restore_check)에 넣고 행 수를 보여 준다. 운영 DB는 그대로다.
#   숫자가 말이 되면(공모전·회원 수가 기억과 맞으면) 운영 DB에 넣는다:
deploy/scripts/restore.sh /opt/yeollimpyo/backups/ylp-<날짜>.sql.gz.age /tmp/restore.key --into-live
#   → DB 이름을 직접 입력해야 진행한다. API를 잠깐 내리고 넣은 뒤 다시 올린다.
shred -u /tmp/restore.key          # 키를 서버에서 지운다
```

- 백업 이후에 생긴 가입·찜·의견은 사라진다(하루 한 번 백업이므로 최대 24시간).
- 복구 뒤 로그인이 풀릴 수 있다(토큰은 Redis에 있다). 다시 로그인하면 된다.

**복구 연습(분기에 한 번)**: 위에서 `--into-live` 없이 확인용 DB까지만 한다. 날짜와 행 수를 `backup-restore-record.md`에 한 줄 더한다. 백업은 풀어 봐야 백업이다.

## 7. 그 밖

- **지도만 안 뜬다**: 브라우저 개발자 도구의 Console에 "Content Security Policy" 오류가 있으면 Nginx의 허용 목록에 없는 주소다. `deploy/nginx/templates/default.conf.template`의 `Content-Security-Policy` 줄에 그 주소를 더해 배포한다. 오류가 없으면 카카오 개발자 콘솔에 지금 도메인이 등록됐는지 본다.
- **메일이 안 간다**: `docker logs yeollimpyo-api-<색>-1 | grep -i mail`. 메일 서비스의 하루 한도, SPF·DKIM을 본다. 관리자 현황의 "최근 7일 알림 실패".
- **429가 많다**: Nginx가 한 주소에서 초당 20번을 넘는 `/api` 요청을 막는다. 정상 사용자가 걸린다면(학교처럼 여러 명이 한 주소로 나오는 곳) 템플릿의 `rate=20r/s`를 올린다.
- **Nginx 설정을 고쳤는데 반영이 안 된다**: 템플릿은 컨테이너가 만들어질 때만 읽는다. 배포 스크립트가 바뀐 것을 알아채 다시 만든다. 손으로 하려면 `docker restart`가 아니라 컨테이너를 다시 만들어야 한다(지금 버전을 다시 배포).
- **관리자 인증 앱을 잃어버렸다**: `deploy/scripts/app-command.sh create-admin --app.admin.email=<이메일> --app.admin.reset=true`.
- **`AUTH_JWT_SECRET`이 새어 나갔다**: `.env`의 값을 바꾸고 다시 배포한다. 모두 로그아웃되고, 관리자 인증 앱 등록도 위 명령으로 다시 해야 한다(그 값으로 암호화해 두었기 때문).

## 연락처와 계정 (직접 채운다)

| 무엇 | 어디 |
|---|---|
| 서버 콘솔 | |
| 도메인 등록 업체 | |
| 메일 서비스 | |
| 백업 저장소 | |
| 백업 키 보관 위치 두 곳 | |
