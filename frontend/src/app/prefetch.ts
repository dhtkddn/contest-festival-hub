import type { QueryClient } from '@tanstack/react-query'
import { EMPTY_FILTERS, parseFilters } from '../entities/contest/filters'
import { contestQueries } from '../entities/contest/queries'
import { readMyLevel } from '../entities/contest/useMyLevel'

/**
 * 처음 연 주소가 홈이나 공모전 목록이면, 화면을 그리기 전에 목록 요청을 먼저 보낸다(8단계).
 * 화면이 그려진 뒤에 부르면 글꼴 파일 수십 개가 먼저 줄을 서서 목록이 늦게 온다(가장 큰 내용이 그 목록이다).
 * 화면은 같은 키로 찾으므로 요청이 두 번 나가지 않는다. 실패해도 화면이 다시 부른다.
 */
export function prefetchForPath(client: QueryClient, pathname: string, search: string) {
  if (pathname === '/') {
    const level = readMyLevel()
    const base = { ...EMPTY_FILTERS, level: level ? [level] : [] }
    void client.prefetchInfiniteQuery(contestQueries.list(base))
    void client.prefetchInfiniteQuery(contestQueries.list({ ...base, sort: 'latest' }))
  } else if (pathname === '/contests') {
    const filters = parseFilters(new URLSearchParams(search))
    if (filters.view !== 'calendar') void client.prefetchInfiniteQuery(contestQueries.list(filters))
  }
}
