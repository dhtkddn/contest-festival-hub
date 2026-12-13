# 열림표 (contest-festival-hub)

공모전과 지역 축제를 한곳에 모아, 내가 참가할 수 있는 것만 골라 보고, 마감 전에 알림을 받는 웹·앱 서비스.

현재 1단계(저장소 뼈대). 진행 상황은 [`docs/STATUS.md`](docs/STATUS.md), 문서는 [`docs/`](docs/).

## 로컬 실행

```bash
cd deploy/compose && cp .env.example .env   # 비밀번호 채우기
docker compose up -d --wait
cd ../../backend && DB_PASSWORD=<위 값> ./gradlew bootRun
cd ../frontend && npm ci && npm run dev    # http://localhost:5173
```

필요한 것: Java 25, Node 22, Docker.
