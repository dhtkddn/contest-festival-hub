# 8단계 계획: 성능 (부하 테스트 전후 비교)

브리프 12절. 완료 조건: 보고서 완성(`docs/performance/README.md`).

| 순서 | 무엇 | 확인 |
|---|---|---|
| 1 | 시험 자료 만들기 명령: 견본 공모전 1만(`generate-samples`), 회원 1만·찜 10만(`generate-loadtest`). 가짜 표시, prod 거부 | `LoadTestDataIT` |
| 2 | 부하 전용 Compose(`loadtest/`), k6 시나리오 4개(마감 임박 폭주, 필터 조합, 상세, 로그인 후 찜) | 10명으로 짧게 돌려 실패 0 |
| 3 | 측정 1: 조회용 보조 인덱스를 빼고(부하 DB에서만) 캐시 없이 | `loadtest/results/1-*.json` |
| 4 | 병목 확인: MySQL 문장 통계와 EXPLAIN ANALYZE | 보고서에 실행 계획 |
| 5 | 측정 2: 인덱스 적용 | `2*-*.json` |
| 6 | 측정 3: Redis 캐시 적용 | `3-*.json`, `ContestListCacheIT` |
| 7 | 여유 확인(동시 300, 500명) | `4-*.json` |
| 8 | 웹: Lighthouse 모바일 전후, 첫 화면 JS·CSS 줄이기 | 보고서 |

목표: 공모전 목록 API p95 200ms 이하(동시 100명). 운영 서버가 2코어라 앱·DB·Redis를 CPU 두 개에 묶고 잰다. 실제 서버에서의 수치는 9단계 뒤에 다시 잰다.
