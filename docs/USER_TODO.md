# 사용자가 할 일

돈이 들거나, 본인 계정·인증이 필요하거나, 비밀 값을 넣는 일만 여기 있다. **기다리는 기간이 있는 일부터, 그다음 필요한 시점이 빠른 순서.**
비밀 값은 저장소에 넣지 않는다. 서버의 `.env`(저장소 밖)에 넣는다. 자리와 이름은 `.env.example`에 있다(1단계에서 만든다).

## 기다리는 기간이 있는 일 (가장 먼저)

| 번호 | 할 일 | 언제까지 | 비용 | 예상 시간 |
|---|---|---|---|---|
| U7 | Google Play Console 개인 계정 가입과 본인 확인. 확인 심사에 며칠 걸릴 수 있다 | **4단계 시작 전(4주차)**. 5주차에 비공개 테스트를 시작해야 함 | 등록비 25달러로 알려짐(미확인) | 1시간 + 대기 |
| U13 | Android 업로드 서명 키 만들기: `mobile/scripts/make-keystore.sh <저장소 밖 경로>`(비밀번호는 실행 중에 직접 입력). 파일과 비밀번호를 안전한 곳 두 군데에 보관. 잃으면 같은 앱으로 다시 올릴 수 없다. 절차는 `docs/app-release.md` | 비공개 테스트 첫 빌드 전 | 0 | 10분 |
| U10 | 비공개 테스트 테스터 12명 모으기(**지금 시작**: 가족·지인에게 미리 부탁, Google 계정 이메일을 받아 둠), 14일 연속 참여 유지 | 명단은 4주차까지, 참여는 5주차 시작 ~ 7주차 끝 | 0 | |

비공개 테스트 규칙(공식): 2023-11-13 이후 만든 개인 계정은 테스터 12명 이상이 14일 연속 참여한 뒤에 프로덕션 신청 가능. https://support.google.com/googleplay/android-developer/answer/14151465

## 필요한 시점 순서

| 번호 | 할 일 | 언제까지 | 비용 | 예상 시간 |
|---|---|---|---|---|
| U0 | 관문 A 답하기 (`gate-A-report.md`) | 지금 | 0 | 15분 |
| U1 | Oracle Cloud 가입, A1 인스턴스(2 OCPU, 12GB, Ubuntu) 생성 | 1단계 중(1주차). 실제 사용은 9단계 | 0 (카드 등록 필요) | 1시간 |
| ~~U3~~ | ~~초기 데이터 스프레드시트 전달~~ 완료(2026-12-13). 지난 회차 38건 탭이 있으면 추가로 전달 | R3 전 | 0 | 5분 |
| U4 | 공공데이터포털(data.go.kr) 가입 → "전국문화축제표준데이터" 검색 → **CSV 파일 내려받기** → 파일을 저에게 주거나, 서버에서 `--app.command=import-festivals --app.import.file=<파일 경로>` 실행(방법은 CLAUDE.md "명령"). **2026-12-13 파일 받음, 로컬에서 실행 확인(추가 1361, 갱신 21, 건너뜀 8).** 운영 서버에 넣을 때는 그 무렵 파일을 새로 내려받아 다시 실행 | 받음. 운영 반영은 9단계 | 0 | 15분 |
| U5 | 카카오 개발자(developers.kakao.com) 앱 등록 → 앱 키의 **JavaScript 키** 복사 → 플랫폼에 사이트 도메인 등록(로컬 확인은 `http://localhost:5173`, 앱은 `https://localhost`, 9단계에 운영 도메인) → `frontend/.env.local`에 `VITE_KAKAO_MAP_KEY=키`. 없으면 "내 주변 축제"는 지도 없이 거리순 목록만 나온다 | 9단계 전(급하지 않음) | 0 (한도 미확인) | 20분 |
| U6 | 메일 서비스(Brevo) 가입, SMTP 키 발급. 도메인 구입 후 SPF·DKIM 설정. 서버 환경 변수 `MAIL_HOST`, `MAIL_PORT`, `MAIL_USERNAME`, `MAIL_PASSWORD`, `MAIL_SMTP_AUTH=true`, `MAIL_SMTP_STARTTLS=true`, `MAIL_FROM`에 넣는다. 가입·재설정 메일은 로컬 Mailpit으로 확인했고 실제 서비스로는 아직 못 보내 봤다 | 9단계 전. 로컬은 Mailpit이라 없어도 진행 | 0 | 30분 |
| U8 | Firebase(console.firebase.google.com) 프로젝트 만들기 → Android 앱 추가(패키지 이름 `kr.yeollimpyo.app`) → `google-services.json`을 내려받아 `mobile/android/app/`에 둔다(저장소에는 올라가지 않는다) → 프로젝트 설정 > 서비스 계정 > "새 비공개 키 생성"으로 받은 JSON을 서버의 저장소 밖 경로에 두고 `FCM_CREDENTIALS_FILE=<경로>`. 두 파일 모두 저에게 보내지 않는다. 없으면 앱은 뜨지만 푸시는 오지 않는다 | **지금(7단계 기기 확인에 필요)** | 0 | 30분 |
| U17 | 앱을 기기에서 확인: Node 24, JDK 21, Android Studio 설치 → `docs/app-release.md`대로 확인용 APK를 만들어 휴대폰에 설치(또는 GitHub Actions의 `yeollimpyo-debug-apk` 산출물) → 같은 문서의 "기기에서 확인할 것" 9가지를 해 보고 결과를 알려 준다. **7단계 완료 조건(푸시와 딥링크 확인)이 이것이다. 저는 이 환경에서 기기를 띄울 수 없다** | 9단계 전 | 0 | 1시간 |
| U12 | Sentry 가입 → Spring Boot 프로젝트 만들기 → DSN을 서버 `.env`의 `SENTRY_DSN`에. GA4는 넣지 않았다(사용 기록을 직접 센다) | 첫 배포 뒤 | 0 (Sentry 무료 등급 미확인) | 20분 |
| U9 | 실제 공모전 100건 이상 입력(관리자 화면 또는 CSV) | 9단계 전(6~8주차) | 0 | 3~4시간 |
| U2 | 이름 "열림표"의 상표(KIPRIS) 확인, 도메인 구입 | 9단계 전(7주차) | 미확인 | 20분 |
| U14 | SonarCloud 가입·저장소 연결(토큰은 GitHub 저장소 Secrets에 `SONAR_TOKEN`), NVD API 키 발급(Secrets에 `NVD_API_KEY`) | 가능하면 3단계 전, 늦어도 11단계 | 0 | 30분 |
| ~~U15~~ | ~~지도 경계 데이터 SGIS 키~~ **필요 없어짐**(2026-12-13). 키 없이 쓸 수 있는 공개 가공본(출처 표시 조건)으로 바꿨다. `data/geo/README.md` | | 0 | |
| U16 | 운영 서버에서 관리자 계정 만들기: `ADMIN_PASSWORD='12자 이상' ... --app.command=create-admin --app.admin.email=<내 이메일>`(CLAUDE.md "명령"). 화면에 한 번 나오는 값을 휴대폰 인증 앱(Google Authenticator 등)에 넣는다. 비밀번호와 그 값은 저에게 알려 주지 않는다 | 9단계(8주차) | 0 | 10분 |
| U11 | 서버에서 초기 설정·배포 명령 실행. **순서는 아래 "U11 서버에서 할 일 (순서대로)"** | 9단계(8주차) | 0 | 2~3시간 |
| U18 | 백업 준비: 내 컴퓨터에서 `age-keygen`으로 키를 만들어 **두 군데에 보관**(잃으면 백업을 못 푼다. 저에게 보내지 않는다), 서버 밖 저장소 가입(Cloudflare R2 10GB 무료 또는 Backblaze B2 10GB 무료), 서버에서 `rclone config` | 첫 배포 날 | 0 (R2는 카드 등록이 필요하다고 알려짐, 미확인) | 30분 |
| U19 | 감시 가입: UptimeRobot(무료 모니터 50개·5분 간격)에 `https://<도메인>/api/v1/ping` 등록, healthchecks.io에 하루 주기 확인 하나(주소를 `.env`의 `BACKUP_PING_URL`에), 알림 받을 Discord 또는 Slack 웹훅 하나(`ALERT_WEBHOOK_URL`) | 첫 배포 날 | 0 | 20분 |
| U20 | GitHub 저장소에 배포용 값 넣기(Secrets 4개, Variables 2개)와 Packages 공개 범위. `deploy.md` 9번 | 첫 배포 날 | 0 | 20분 |
| U21 | 이용약관과 개인정보 처리방침 글을 정해 주기(지금은 "출시 전에 올라와요" 자리만 있다. 내용은 지어내지 않았다). 수집하는 것: 이메일, 비밀번호(해시), 학교급·관심 분야, 찜, 알림 설정, 기기 푸시 토큰, 개인을 가리키지 않는 사용 기록 | 1차 출시 전 | 0 | 1~2시간 |

## 지금 상태 (2026-12-15 밤)

- 사이트가 떠 있다: https://yeollimpyo.com (`www`로 들어와도 넘어간다). main에 합치면 GitHub Actions가 자동으로 배포한다.
- 끝낸 것: 서버(Oracle Cloud Japan Central, Ubuntu 24.04, A1.Flex 2 OCPU·12GB), 공인 IP, 80·443 열기, 가비아 A 레코드(`@`, `www`), U11의 1~8번(처음 설정, `.env`, 인증서, 첫 배포, 초기 데이터, cron, 관리자), 백업 키와 첫 백업, 카카오 콘솔에 `https://yeollimpyo.com` 등록.
- 남은 것(출시 전)
  1. ~~메일(U6)~~ 끝(2026-12-15): Brevo 무료(하루 300통), 가비아 DNS에 Brevo 확인 값·DKIM 2개·DMARC, `.env`의 메일 값. 가입 인증 메일이 실제로 도착했다. **Brevo의 SMTP 키는 1년 뒤(2027-12-15)에 끝나고, 90일 동안 한 통도 안 보내도 끝난다.** 끝나면 새로 만들어 `.env`의 `MAIL_PASSWORD`를 바꾸고 다시 배포한다
  2. ~~약관·개인정보 처리방침~~ 끝(2026-12-16): 빈칸을 채워 화면에 올렸다(근거는 `docs/legal/README.md`). 문의 주소는 새로 만든 문의 전용 Gmail. **이 메일함을 가끔 확인한다**(개인정보 관련 요청은 10일 안에 답해야 한다). 화면(`/terms`, `/privacy`)을 읽어 보고 고칠 곳이 있으면 알려 주기
  3. 실제 축제 CSV를 서버 `/opt/yeollimpyo/import/`에 올리고 `import-festivals`
  4. 실제 주소에서 카카오맵이 뜨는지 보기(`/festivals/nearby`)
  5. 관리자 다시 만들기(`create-admin`에 `--app.admin.reset=true`). 처음 만들 때 화면에 나온 값이 대화에 남았으므로 출시 전에 바꾼다
- 남은 것(급하지 않음): 모니터링(U19), 서버 밖 백업(rclone), 백업 키 파일을 한 곳 더 복사, 안 쓰는 VCN 2개 지우기, Oracle 요금제와 1달러 예산 알림 확인.
- 백업 키를 다시 만들 일이 있으면: 내 컴퓨터의 age가 긴 `age1pq1…` 키를 내면 `age-keygen -pq=false -o <파일>`로 만든다(서버의 age 1.1.1은 긴 키를 못 쓴다).

## U11 서버에서 할 일 (순서대로)

자세한 설명과 막혔을 때 볼 곳은 `deploy.md`(같은 번호). 명령의 `<...>`는 내 값으로 바꾼다. **2026-12-15에 실제 서버에서 이 순서로 한 번 돌렸다.** 막히면 화면에 나온 글을 그대로 알려 주면 된다(비밀 값은 빼고).

먼저 되어 있어야 하는 것: U1(서버), U2(도메인. A 레코드를 서버 IP로). U6(메일), U18(서버 밖 백업), U19(감시)는 없어도 사이트는 뜨지만 출시 전에 채운다(2026-12-15에는 이 셋 없이 먼저 올렸다).

```bash
# 1. 서버 처음 설정 (서버의 기본 계정에서. Oracle은 ubuntu)
sudo apt-get update && sudo apt-get install -y git
sudo install -d -o "$USER" /opt/yeollimpyo
git clone https://github.com/dhtkddn/contest-festival-hub.git /opt/yeollimpyo/repo
sudo bash /opt/yeollimpyo/repo/deploy/scripts/server-init.sh deploy
sudo chown -R deploy:deploy /opt/yeollimpyo/repo
#    → 창을 닫기 전에 새 창에서 ssh deploy@<서버 IP> 가 되는지 확인
#    → Oracle Cloud면 콘솔의 Security List에 80, 443 수신 규칙 추가

# 2. (내 컴퓨터) 백업 키 만들기: age-keygen -pq=false -o yeollimpyo-backup.key  → "Public key" 값을 복사 (옛 판 age는 -pq=false 없이)

# 3. 값 채우기 (여기부터 deploy 계정)
cp /opt/yeollimpyo/repo/deploy/compose/.env.prod.example /opt/yeollimpyo/.env
chmod 600 /opt/yeollimpyo/.env
nano /opt/yeollimpyo/.env          # DOMAIN, WWW_REDIRECT, 비밀번호들, AUTH_JWT_SECRET, BACKUP_AGE_RECIPIENT, 메일 값

# 4. 인증서
cd /opt/yeollimpyo/repo
deploy/scripts/issue-cert.sh <내 이메일>

# 5. 첫 배포: U20을 마치고 GitHub의 Actions > Deploy > Run workflow 를 누른다(이미지를 만들어 올리고 이 서버에 배포까지 한다)
#    손으로 하려면: deploy/scripts/deploy.sh ghcr.io/dhtkddn/contest-festival-hub/api:<커밋 SHA>

# 6. 날마다 도는 일(백업, 인증서 갱신, 디스크 확인). 이것만 처음 계정(ubuntu)에서 돌린다. deploy 계정에는 sudo가 없다
sudo /opt/yeollimpyo/repo/deploy/scripts/install-cron.sh deploy

# 7. 서버 밖 백업
rclone config                       # 저장소 등록
nano /opt/yeollimpyo/.env           # BACKUP_RCLONE_REMOTE, BACKUP_PING_URL, ALERT_WEBHOOK_URL
deploy/scripts/backup.sh            # 한 번 돌려 올라가는지 확인

# 8. 데이터와 관리자
cp -r /opt/yeollimpyo/repo/data/initial /opt/yeollimpyo/import/
deploy/scripts/app-command.sh import-initial --app.import.dir=/import/initial
deploy/scripts/app-command.sh import-festivals --app.import.file=/import/<새로 받은 축제 파일>.csv
deploy/scripts/app-command.sh create-admin --app.admin.email=<내 이메일>     # U16. 비밀번호는 물어볼 때 입력
```

끝난 뒤 확인: `https://<도메인>`이 열리는지, 가입 메일이 오는지, `/admin`에 로그인되는지, 카카오 콘솔에 `https://<도메인>`을 등록한 뒤 "내 주변 축제"에 지도가 뜨는지(안 뜨면 `runbook.md` 7번), 복구 연습 한 번(`runbook.md` 6번).

## U1 서버 대안 (A1 생성이 안 될 때)

기준(1순위): Oracle Cloud Always Free의 Ampere A1. 2026-12-13 공식 문서 확인: 한 달 1,500 OCPU 시간과 9,000GB 시간(2 OCPU, 12GB에 해당), 블록 저장소 200GB, 밖으로 나가는 데이터 월 10TB. 7일 동안 CPU·네트워크·메모리 사용이 모두 20% 아래면 회수될 수 있다고 적혀 있다. https://docs.oracle.com/iaas/Content/FreeTier/resourceref.htm

| 대안 | 내용 | 비용 | 확인 |
|---|---|---|---|
| 1. 다른 무료 등급: AWS 새 계정 무료 플랜 | 가입 때 100달러, 과제를 하면 최대 100달러 더. 가입 뒤 6개월 또는 크레딧을 다 쓸 때까지. 끝나면 계정이 멈추고 90일 안에 유료로 바꾸지 않으면 지워진다. 이 크레딧으로 Lightsail 4GB(월 24달러)를 쓰면 4개월쯤 | 0 (최대 6개월) | 2026-12-13 공식 FAQ. https://aws.amazon.com/free/free-tier-faqs/ |
| 2. 유료 VM: Hetzner Cloud CX23 | 2 vCPU, 4GB, 40GB. 월 5.99유로(세금 별도). 유럽에만 있어 한국에서 느리다(응답마다 0.2~0.3초가 더 걸린다고 어림. 재 보지 않았다). 확인한 날 공식 페이지에 "지금은 만들 수 없음"으로 나왔다 | 월 약 1만 원(환율 미확인) | 2026-12-13 공식 가격 페이지. https://www.hetzner.com/cloud/cost-optimized/ |
| (참고) AWS Lightsail | 2GB 월 12달러, 4GB 월 24달러. 서울 리전 가격이 같은지는 페이지에 없었다. 2GB로는 Prometheus·Grafana를 빼야 한다 | 월 1만 원 넘음 | 2026-12-13 공식 가격 페이지 |

**월 1만 원 이하로 4GB 이상을 한국 가까이에서 주는 곳은 공식 페이지로 확인한 것이 없다.** 국내 업체는 확인하지 못했다.

4GB 서버에서는 `.env`에 `API_MEM_LIMIT=768m`, `MYSQL_MEM_LIMIT=1g`, `PROMETHEUS_RETENTION=7d`를 넣는다(`.env.prod.example`의 맨 아래). 스크립트는 우분투 22.04·24.04면 어디서든 같다(amd64, arm64 모두). 4GB에서 실제로 띄워 보지는 않았다.

## 예산 (브리프: 총 3~5만 원)

Play 등록비 약 25달러(미확인, 약 3.5만 원) + 도메인(미확인). **관문 A 결정: 저렴한 도메인 확장자로 맞추되 5.5만 원까지 허용. Play 스토어 등록은 빼지 않는다**("앱으로 배포했다"의 근거). 도메인은 등록비를 뺀 남은 예산(약 1.5~2만 원 이하, 첫해와 갱신 가격 모두) 안에서 고른다.
