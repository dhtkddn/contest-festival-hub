# 부하 시험 (k6)

결과와 해석은 `docs/performance/README.md`. 여기는 다시 돌리는 방법만 적는다.
**부하 시험용 자료는 가짜다(견본 표시, `@loadtest.invalid` 주소). 운영 DB에는 넣지 않는다. 명령이 prod 환경에서는 거부한다.**

## 준비

```bash
cd loadtest && cp .env.example .env        # 부하 DB에만 쓰는 비밀번호를 채운다
docker compose up -d --wait                # MySQL 3307, Redis 6380 (CPU 0, 1번에 묶음)
cd ../backend && ./gradlew bootJar

# 자료 넣기: 분야와 초기 12건 → 견본 공모전 1만 → 회원 1만과 찜 10만
export DB_PORT=3307 DB_NAME=yeollimpyo_perf DB_PASSWORD=<.env의 값> REDIS_PORT=6380 APP_ENVIRONMENT=local
export LOADTEST_PASSWORD=<시험용 회원이 함께 쓸 비밀번호, 12자 이상>
J="java -jar build/libs/backend-0.0.1-SNAPSHOT.jar --spring.main.web-application-type=none"
$J --app.command=import-initial --app.import.dir=../data/initial
$J --app.command=generate-samples --app.samples.count=10000 --app.samples.festivals=0
$J --app.command=generate-loadtest
```

## 돌리기

```bash
cd loadtest
DB_PASSWORD=... AUTH_JWT_SECRET=... ./app.sh &      # 앱을 CPU 0, 1번, 힙 1GB로 띄운다
LOADTEST_PASSWORD=... ./run.sh 3-cache             # 네 시나리오를 차례로. 결과는 results/3-cache-<시나리오>.json
VUS=300 SCENARIOS="rush filter" ./run.sh 4-cache-300vu
```

- 보고서에 남길 결과는 `docs/performance/results/`로 옮기고 `python3 chart.py > ../docs/performance/p95.svg`로 그래프를 다시 만든다(`loadtest/results/`는 저장소에 올리지 않는다).
- 캐시를 끄고 재려면 `./app.sh --app.cache.contest-list.enabled=false`.
- `sql/1-drop-indexes.sql`, `sql/2-restore-indexes.sql`은 8단계의 측정 1, 2a를 다시 해 보려는 사람을 위한 기록이다. V8까지의 스키마에서만 맞는다(V9가 인덱스를 바꿨다).
- k6는 CPU 2, 3번에서만 돈다. 코어가 4개보다 적은 컴퓨터에서는 `run.sh`와 `app.sh`, `docker-compose.yml`의 CPU 번호를 고친다.

## 시나리오 (`contests.js`)

| 이름 | 무엇 |
|---|---|
| `rush` | 마감 전날 저녁. 모두가 "접수 중, 마감 임박순" 첫 쪽을 보고 30%는 다음 쪽 |
| `filter` | 학교급에 분야·참가 형태·진행 방식·주최 유형·지역 제한 없음·나이·정렬을 섞음 |
| `detail` | 아무 공모전 상세 |
| `bookmark` | 사용자마다 한 번 로그인한 뒤 찜하기 → 찜 표시 읽기 → 찜 목록 → 풀기 |

"동시 사용자 100명"은 100명이 0.5~1.5초에 한 번씩 누르는 것으로 잡았다(초당 약 100건).
