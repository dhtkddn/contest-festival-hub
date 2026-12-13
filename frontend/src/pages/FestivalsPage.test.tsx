import { render, screen, within } from '@testing-library/react'
import userEvent from '@testing-library/user-event'
import { afterEach, beforeEach, describe, expect, it, vi } from 'vitest'
import { createMemoryRouter } from 'react-router'
import { AppProviders } from '../app/App'
import { routes } from '../app/router'
import { SIDO_SHAPES } from '../features/festival-map/sidoShapes.generated'

let requests: URL[] = []

const festival = {
  id: 7, name: '강남 빛 축제', sidoCode: '11', sidoName: '서울', sigunguCode: '11680', sigunguName: '강남구',
  place: '삼성역 일대', startDate: '2026-12-20', endDate: '2026-12-27', status: 'UPCOMING', daysUntilStart: 7, isSample: false,
}

beforeEach(() => {
  requests = []
  vi.stubGlobal('fetch', vi.fn(async (req: Request) => {
    const url = new URL(req.url)
    requests.push(url)
    let body: unknown
    if (url.pathname === '/api/v1/festivals/region-counts') {
      const sido = url.searchParams.get('sido')
      body = sido
        ? { from: url.searchParams.get('from'), to: null, level: 'SIGUNGU', sido, total: 4, unknownCount: 1,
            regions: [{ code: '11110', name: '종로구', count: 1 }, { code: '11680', name: '강남구', count: 2 }] }
        : { from: url.searchParams.get('from'), to: url.searchParams.get('to'), level: 'SIDO', sido: null, total: 9, unknownCount: 0,
            regions: SIDO_SHAPES.map((s) => ({ code: s.code, name: s.name, count: s.code === '11' ? 4 : s.code === '26' ? 5 : 0 })) }
    } else {
      body = { items: [festival], nextCursor: null, totalCount: 1 }
    }
    return new Response(JSON.stringify(body), { status: 200, headers: { 'Content-Type': 'application/json' } })
  }))
})
afterEach(() => vi.unstubAllGlobals())

function renderAt(path: string) {
  const router = createMemoryRouter(routes, { initialEntries: [path] })
  render(<AppProviders router={router} />)
  return router
}

describe('축제 전국 지도', () => {
  it('시도 16개 조각을 낭독기가 "서울, 축제 4건"처럼 읽고, 같은 숫자를 목록으로도 보여 준다', async () => {
    renderAt('/festivals')

    expect(await screen.findByRole('button', { name: '서울, 축제 4건' })).toBeInTheDocument()
    const pieces = screen.getAllByRole('button', { name: /, 축제 \d+건$/ })
    expect(pieces.filter((el) => el.tagName === 'path')).toHaveLength(16)

    const counts = screen.getByRole('region', { name: '지역별 축제 수' })
    const rows = within(counts).getAllByRole('button')
    expect(rows).toHaveLength(16)
    expect(rows[0]).toHaveTextContent('부산5개') // 많은 순
    expect(screen.getByText('9개')).toBeInTheDocument()
  })

  it('시도를 키보드로 고르면 주소에 담기고 시군구별 수와 그 지역 축제가 나온다. Esc로 전국으로 돌아온다', async () => {
    const router = renderAt('/festivals')
    const seoul = await screen.findByRole('button', { name: '서울, 축제 4건' })

    seoul.focus()
    await userEvent.keyboard('{Enter}')

    expect(router.state.location.search).toBe('?sido=11')
    expect(await screen.findByRole('heading', { level: 1, name: '서울 축제' })).toBeInTheDocument()
    const counts = await screen.findByRole('region', { name: '서울 시군구별 축제 수' })
    expect(await within(counts).findByRole('button', { name: /강남구/ })).toHaveTextContent('2개')
    expect(screen.getByText(/시군구가 등록되지 않은 축제가 1개/)).toBeInTheDocument()
    expect(await screen.findByRole('link', { name: /강남 빛 축제/ })).toHaveAttribute('href', '/festivals/7')
    // 확대된 시도의 시군구 조각도 버튼이다
    expect(await screen.findByRole('button', { name: '강남구, 축제 2건' })).toBeInTheDocument()

    await userEvent.click(within(counts).getByRole('button', { name: /강남구/ }))
    expect(router.state.location.search).toBe('?sido=11&sigungu=11680')
    expect(await screen.findByRole('heading', { level: 1, name: '서울 강남구 축제' })).toBeInTheDocument()
    expect(requests.some((u) => u.pathname === '/api/v1/festivals' && u.searchParams.get('sigungu') === '11680')).toBe(true)

    await userEvent.keyboard('{Escape}')
    expect(router.state.location.search).toBe('')
    expect(screen.getByRole('heading', { level: 1, name: '전국 축제 지도' })).toBeInTheDocument()
  })

  it('기간을 바꾸면 그 기간으로 다시 세고, 주소에는 기간 이름이 남는다', async () => {
    const router = renderAt('/festivals?sido=11')
    await screen.findByRole('heading', { level: 1, name: '서울 축제' })

    await userEvent.click(screen.getByRole('button', { name: '다음 달' }))

    expect(router.state.location.search).toBe('?period=next-month&sido=11')
    const last = requests.filter((u) => u.pathname === '/api/v1/festivals/region-counts').at(-1)!
    expect(last.searchParams.get('from')).toMatch(/^\d{4}-\d{2}-01$/)
    expect(last.searchParams.get('to')).toMatch(/^\d{4}-\d{2}-(28|29|30|31)$/)
    expect(screen.getByRole('link', { name: '목록으로 보기' })).toHaveAttribute('href', '/festivals/list?period=next-month&sido=11')
  })
})
