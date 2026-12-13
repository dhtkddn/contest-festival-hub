#!/usr/bin/env bash
# 부하 시험용으로 앱을 띄운다. 운영 서버(2코어)에 맞춰 CPU 0, 1번에서만 돌고 힙은 1GB다.
# 쓰기: DB_PASSWORD=... AUTH_JWT_SECRET=... ./app.sh   (추가 설정은 뒤에 붙인다. 예: --app.cache.contest-list.enabled=false)
set -euo pipefail
cd "$(dirname "$0")/../backend"
exec taskset -c 0,1 java -XX:ActiveProcessorCount=2 -Xms1g -Xmx1g -jar build/libs/backend-0.0.1-SNAPSHOT.jar \
  --spring.datasource.url="jdbc:mysql://localhost:3307/yeollimpyo_perf?serverTimezone=Asia/Seoul&characterEncoding=UTF-8" \
  --spring.data.redis.port=6380 --app.environment=local --app.auth.cookie-secure=false "$@"
