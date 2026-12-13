import { render, screen, within } from '@testing-library/react'
import userEvent from '@testing-library/user-event'
import { afterEach, beforeEach, describe, expect, it, vi } from 'vitest'
import { createMemoryRouter } from 'react-router'
import { AppProviders } from '../app/App'
import { routes } from '../app/router'
import type { Schemas } from '../shared/api/client'

const contest = (over: Partial<Schemas['ContestSummary']>): Schemas['ContestSummary'] => ({
  id: 1, title: '청소년 과학 탐구대회', hostName: '국립과학관', status: 'OPEN', dDay: 2,
  applyStart: null, applyEndDate: '2026-12-15', applyEndTime: null, firstCome: false,
  targets: ['HIGH'], categories: [], participation: ['TEAM'], hostTypes: ['PUBLIC'], progressMode: 'ONLINE',
  regionRestrictionText: null, ageMin: null, ageMax: null, affiliationText: null, totalPrizeKrw: 3_000_000,
  isSample: false, ...over,
})

let requests: URL[] = []

function respond(handler: (url: URL) => unknown, status = 200) {
  vi.stubGlobal('fetch', vi.fn(async (req: Request) => {
    const url = new URL(req.url)
    requests.push(url)
    const body = url.pathname === '/api/v1/categories' ? [{ id: 1, name: '과학', children: [] }] : handler(url)
    return new Response(JSON.stringify(body), {
      status: url.pathname === '/api/v1/categories' ? 200 : status,
      headers: { 'Content-Type': status >= 400 ? 'application/problem+json' : 'application/json' },
    })
  }))
}

function renderAt(path: string) {
  const router = createMemoryRouter(routes, { initialEntries: [path] })
  render(<AppProviders router={router} />)
  return router
}

beforeEach(() => { requests = [] })
afterEach(() => vi.unstubAllGlobals())

describe('공모전 목록', () => {
  it('카드에 D-day, 이름, 주최, 대상, 상금을 보여 주고 건수를 알린다', async () => {
    respond(() => ({ items: [contest({})], nextCursor: null, totalCount: 1 }))
    renderAt('/contests')

    const list = await screen.findByRole('list', { name: '' })
    const row = within(list).getByRole('link')
    expect(row).toHaveTextContent('D-2')
    expect(row).toHaveTextContent('청소년 과학 탐구대회')
    expect(row).toHaveTextContent('국립과학관')
    expect(row).toHaveTextContent('고등학생')
    expect(row).toHaveTextContent('상금 300만 원')
    expect(row).toHaveAttribute('href', '/contests/1')
    expect(screen.getByText('1')).toBeInTheDocument()
  })

  it('주소의 필터로 API를 부르고, 칩을 지우면 주소와 요청이 바뀐다', async () => {
    respond(() => ({ items: [contest({})], nextCursor: null, totalCount: 1 }))
    const router = renderAt('/contests?level=HIGH&noRegionLimit=true')

    await screen.findByText('청소년 과학 탐구대회')
    const first = requests.find((u) => u.pathname === '/api/v1/contests')!
    expect(first.searchParams.getAll('level')).toEqual(['HIGH'])
    expect(first.searchParams.get('noRegionLimit')).toBe('true')

    await userEvent.click(screen.getByRole('button', { name: '고등학생 필터 지우기' }))

    expect(router.state.location.search).toBe('?noRegionLimit=true')
  })

  it('결과가 없으면 필터를 줄이라고 안내한다', async () => {
    respond(() => ({ items: [], nextCursor: null, totalCount: 0 }))
    renderAt('/contests?level=ELEMENTARY')

    expect(await screen.findByText('조건에 맞는 공모전이 없어요')).toBeInTheDocument()
    expect(screen.getByRole('button', { name: '필터 모두 지우기' })).toBeInTheDocument()
  })

  it('서버 오류면 다시 불러오기를 보여 준다', async () => {
    respond(() => ({ status: 500, title: 'Internal Server Error', detail: '잠시 후 다시 시도해 주세요.' }), 500)
    renderAt('/contests')

    expect(await screen.findByText('공고를 불러오지 못했어요', {}, { timeout: 3000 })).toBeInTheDocument()
    expect(screen.getByRole('button', { name: '다시 불러오기' })).toBeInTheDocument()
  })
})
