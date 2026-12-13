import { afterEach, beforeEach, describe, expect, it, vi } from 'vitest'
import { EMPTY_FILTERS } from '../entities/contest/filters'
import { contestQueries } from '../entities/contest/queries'
import { prefetchForPath } from './prefetch'
import { createQueryClient } from './queryClient'

let urls: string[] = []

beforeEach(() => {
  urls = []
  localStorage.clear()
  vi.stubGlobal('fetch', vi.fn(async (input: Request) => {
    urls.push(new URL(input.url).search)
    return new Response(JSON.stringify({ items: [], nextCursor: null, totalCount: 0 }), { headers: { 'Content-Type': 'application/json' } })
  }))
})
afterEach(() => vi.unstubAllGlobals())

describe('첫 화면 자료를 화면보다 먼저 부르기', () => {
  it('홈이면 고른 학교급으로 두 목록을 부르고, 화면이 쓰는 것과 같은 자리에 둔다', async () => {
    localStorage.setItem('yeollimpyo.level', 'HIGH')
    const client = createQueryClient()

    prefetchForPath(client, '/', '')
    await vi.waitFor(() => expect(urls).toHaveLength(2))

    expect(urls.every((u) => u.includes('level=HIGH'))).toBe(true)
    expect(urls.some((u) => u.includes('sort=latest'))).toBe(true)
    const base = { ...EMPTY_FILTERS, level: ['HIGH' as const] }
    // 화면(HomePage)이 같은 키로 찾으므로 다시 부르지 않는다
    await vi.waitFor(() => expect(client.getQueryData(contestQueries.list(base).queryKey)).toBeDefined())
    expect(client.getQueryState(contestQueries.list({ ...base, sort: 'latest' }).queryKey)).toBeDefined()
  })

  it('공모전 목록이면 주소의 필터 그대로 한 번 부른다', async () => {
    prefetchForPath(createQueryClient(), '/contests', '?level=MIDDLE&sort=prize')
    await vi.waitFor(() => expect(urls).toHaveLength(1))
    expect(urls[0]).toContain('level=MIDDLE')
    expect(urls[0]).toContain('sort=prize')
  })

  it('달력 보기와 다른 화면에서는 부르지 않는다', async () => {
    const client = createQueryClient()
    prefetchForPath(client, '/contests', '?view=calendar&month=2026-12')
    prefetchForPath(client, '/festivals', '')
    prefetchForPath(client, '/contests/12', '')
    await new Promise((r) => setTimeout(r, 20))
    expect(urls).toHaveLength(0)
  })
})
