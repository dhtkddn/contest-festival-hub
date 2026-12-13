// 부하 시나리오 4개(브리프 12절). 한 번에 하나씩 돌린다: SCENARIO=rush|filter|detail|bookmark
// 예) k6 run -e SCENARIO=rush -e LABEL=1-baseline contests.js
// "동시 사용자 100명"은 사람 100명이 평균 1초에 한 번 누르는 것으로 잡았다(생각하는 시간 0.5~1.5초).
import http from 'k6/http'
import { check, sleep } from 'k6'
import exec from 'k6/execution'

const BASE = __ENV.BASE_URL || 'http://localhost:8080'
const SCENARIO = __ENV.SCENARIO || 'rush'
const LABEL = __ENV.LABEL || 'run'
const VUS = Number(__ENV.VUS || 100)
const MAX_CONTEST_ID = Number(__ENV.MAX_CONTEST_ID || 10000)

export const options = {
  scenarios: {
    main: {
      executor: 'ramping-vus',
      exec: SCENARIO,
      startVUs: 0,
      stages: [
        { duration: __ENV.RAMP || '15s', target: VUS },
        { duration: __ENV.HOLD || '60s', target: VUS },
      ],
      gracefulStop: '5s',
    },
  },
  summaryTrendStats: ['avg', 'med', 'p(90)', 'p(95)', 'p(99)', 'max'],
  thresholds: {
    // 목표(브리프 12절): 목록 API p95 200ms 이하. 넘어도 측정은 끝까지 한다
    'http_req_duration{kind:list}': ['p(95)<200'],
    'http_req_duration{kind:detail}': ['p(95)<200'],
    'http_req_duration{kind:bookmark}': ['p(95)<200'],
    'http_req_failed{kind:list}': ['rate<0.01'],
  },
}

const LEVELS = ['ELEMENTARY', 'MIDDLE', 'HIGH', 'UNIVERSITY', 'GENERAL']
const PARTICIPATION = ['INDIVIDUAL', 'TEAM', 'ORGANIZATION']
const MODES = ['ONLINE', 'OFFLINE', 'HYBRID', 'SUBMISSION']
const HOSTS = ['GOV', 'PUBLIC', 'COMPANY', 'UNIVERSITY', 'NONPROFIT']
const CATEGORIES = [1, 11, 20, 28, 34, 40, 51, 58] // 대분류 id(초기 데이터 기준)
const SORTS = ['deadline', 'latest', 'prize']

const pick = (list) => list[Math.floor(Math.random() * list.length)]
const think = () => sleep(0.5 + Math.random())

function get(path, kind) {
  const res = http.get(`${BASE}${path}`, { tags: { kind, name: kind } })
  check(res, { '200': (r) => r.status === 200 })
  return res
}

// 1. 마감 전날 저녁: 모두가 "접수 중, 마감 임박순" 첫 화면을 보고 일부는 다음 쪽으로 넘긴다
export function rush() {
  const res = get('/api/v1/contests?status=open', 'list')
  if (Math.random() < 0.3 && res.status === 200) {
    const cursor = res.json('nextCursor')
    if (cursor) get(`/api/v1/contests?status=open&cursor=${encodeURIComponent(cursor)}`, 'list')
  }
  think()
}

// 2. 필터 조합: 학교급은 거의 항상, 나머지는 한두 개를 섞는다
export function filter() {
  const params = [`level=${pick(LEVELS)}`]
  if (Math.random() < 0.6) params.push(`category=${pick(CATEGORIES)}`)
  if (Math.random() < 0.4) params.push(`participation=${pick(PARTICIPATION)}`)
  if (Math.random() < 0.3) params.push(`mode=${pick(MODES)}`)
  if (Math.random() < 0.3) params.push(`hostType=${pick(HOSTS)}`)
  if (Math.random() < 0.2) params.push('noRegionLimit=true')
  if (Math.random() < 0.2) params.push(`age=${10 + Math.floor(Math.random() * 30)}`)
  if (Math.random() < 0.5) params.push(`sort=${pick(SORTS)}`)
  get(`/api/v1/contests?${params.join('&')}`, 'list')
  think()
}

// 3. 상세 조회: 아무 공모전이나
export function detail() {
  get(`/api/v1/contests/${1 + Math.floor(Math.random() * MAX_CONTEST_ID)}`, 'detail')
  think()
}

// 4. 로그인 후 찜: 사용자마다 한 번 로그인하고(측정에서 따로 센다) 찜하기, 찜 표시 읽기, 찜 목록, 풀기를 되풀이한다
let token = null
export function bookmark() {
  if (!token) {
    const email = `load${String(exec.vu.idInTest).padStart(5, '0')}@loadtest.invalid`
    const res = http.post(`${BASE}/api/v1/auth/login`, JSON.stringify({ email, password: __ENV.LOADTEST_PASSWORD }), {
      headers: { 'Content-Type': 'application/json' },
      tags: { kind: 'login', name: 'login' },
    })
    if (!check(res, { '로그인 200': (r) => r.status === 200 })) {
      sleep(1)
      return
    }
    token = res.json('accessToken')
  }
  const auth = { headers: { Authorization: `Bearer ${token}` }, tags: { kind: 'bookmark', name: 'bookmark' } }
  const id = 1 + Math.floor(Math.random() * MAX_CONTEST_ID)
  check(http.put(`${BASE}/api/v1/me/bookmarks/contests/${id}`, null, auth), { '찜 204': (r) => r.status === 204 || r.status === 404 })
  think()
  check(http.get(`${BASE}/api/v1/me/bookmarks/ids`, auth), { '표시 200': (r) => r.status === 200 })
  check(http.get(`${BASE}/api/v1/me/bookmarks/contests`, auth), { '목록 200': (r) => r.status === 200 })
  think()
  check(http.del(`${BASE}/api/v1/me/bookmarks/contests/${id}`, null, auth), { '풀기 204': (r) => r.status === 204 })
  think()
}

export function handleSummary(data) {
  const row = (name) => {
    const m = data.metrics[name]
    return m ? m.values : null
  }
  const out = {
    label: LABEL,
    scenario: SCENARIO,
    vus: VUS,
    requests: row('http_reqs'),
    failed: row('http_req_failed'),
    all: row('http_req_duration'),
    list: row('http_req_duration{kind:list}'),
    detail: row('http_req_duration{kind:detail}'),
    bookmark: row('http_req_duration{kind:bookmark}'),
  }
  const main = { rush: out.list, filter: out.list, detail: out.detail, bookmark: out.bookmark }[SCENARIO] || out.all
  const line = `${LABEL} ${SCENARIO}: 요청 ${out.requests.count}건(${out.requests.rate.toFixed(1)}/초), 실패 ${(out.failed.rate * 100).toFixed(2)}%, `
    + `중앙 ${main.med.toFixed(1)}ms, p95 ${main['p(95)'].toFixed(1)}ms, p99 ${main['p(99)'].toFixed(1)}ms, 최대 ${main.max.toFixed(0)}ms\n`
  return { stdout: line, [`results/${LABEL}-${SCENARIO}.json`]: JSON.stringify(out, null, 2) }
}
