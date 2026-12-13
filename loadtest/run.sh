#!/usr/bin/env bash
# 네 시나리오를 차례로 돌려 results/<이름>-<시나리오>.json에 남긴다.
# 쓰기: LOADTEST_PASSWORD=... ./run.sh 1-baseline   (앱은 8080에 떠 있어야 한다)
set -euo pipefail
label="${1:?이름을 주세요 (예: 1-baseline)}"
cd "$(dirname "$0")"
for scenario in ${SCENARIOS:-rush filter detail bookmark}; do
  # k6는 CPU 2, 3번에서만 돈다(앱·DB가 쓰는 0, 1번을 건드리지 않게)
  docker run --rm --network host --cpuset-cpus 2,3 --user "$(id -u):$(id -g)" -v "$PWD:/work" -w /work \
    -e LOADTEST_PASSWORD -e SCENARIO="$scenario" -e LABEL="$label" -e VUS="${VUS:-100}" \
    -e RAMP="${RAMP:-15s}" -e HOLD="${HOLD:-60s}" -e BASE_URL="${BASE_URL:-http://localhost:8080}" \
    grafana/k6:2.4.0 run --quiet --no-usage-report contests.js 2>&1 | grep -v '^$' | tail -3 || true  # 목표를 넘으면 k6가 99로 끝난다. 측정은 계속한다
  sleep 5
done
