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
  regionRestrictionText: null, ageMin: null, ageMax: null, affiliationText: null, totalPrizeKrw: null,
  isSample: false, ...over,
})

const festivalDetail: Schemas['FestivalDetail'] = {
  id: 2, name: '청계천의 빛', sidoCode: '11', sidoName: '서울', sigunguCode: '11140', sigunguName: '중구', place: '청계광장',
  roadAddress: null, jibunAddress: null, latitude: null, longitude: null, startDate: '2026-12-11', endDate: null,
  status: 'ONGOING', daysUntilStart: null, openingHours: null, fee: null, contact: null, organizer: null, note: null,
  source: 'SHEET', sourceUrl: null, lastVerifiedOn: null, isSample: false,
  links: [{ url: 'https://example.org/f', kind: 'OFFICIAL', primary: true, verifiedOn: null }],
}

let requests: URL[] = []
let handler: (url: URL) => unknown = () => ({})

beforeEach(() => {
  requests = []
  vi.stubGlobal('fetch', vi.fn(async (req: Request) => {
    const url = new URL(req.url)
    requests.push(url)
    const body = url.pathname === '/api/v1/categories'
      ? [{ id: 1, name: '과학', children: [{ id: 11, name: '수학', children: [] }, { id: 12, name: '발명', children: [] }] }]
      : handler(url)
    return new Response(JSON.stringify(body), { status: 200, headers: { 'Content-Type': 'application/json' } })
  }))
})
afterEach(() => vi.unstubAllGlobals())

function renderAt(path: string) {
  const router = createMemoryRouter(routes, { initialEntries: [path] })
  render(<AppProviders router={router} />)
  return router
}

describe('공고 달력', () => {
  it('그 달에 마감하는 공모전을 날짜 칸에 세고, 날짜를 누르면 그날 것만 보여 준다', async () => {
    handler = (url) => ({
      month: url.searchParams.get('month'),
      items: [
        contest({ id: 1, title: '15일 마감 하나', applyEndDate: '2026-12-15' }),
        contest({ id: 2, title: '15일 마감 둘', applyEndDate: '2026-12-15' }),
        contest({ id: 3, title: '20일 마감', applyEndDate: '2026-12-20' }),
      ],
    })
    renderAt('/contests?view=calendar&month=2026-12&level=HIGH')

    const day = await screen.findByRole('button', { name: '12월 15일, 마감 2건' })
    expect(screen.getByRole('button', { name: '12월 16일, 마감 0건' })).toBeDisabled()
    expect(screen.getAllByRole('link', { name: /마감/ })).toHaveLength(3)
    const call = requests.find((u) => u.pathname === '/api/v1/contests/calendar')!
    expect(call.searchParams.get('month')).toBe('2026-12')
    expect(call.searchParams.get('level')).toBe('HIGH')

    await userEvent.click(day)

    expect(screen.getAllByRole('link', { name: /마감/ })).toHaveLength(2)
    expect(screen.queryByText('20일 마감')).not.toBeInTheDocument()
  })

  it('다음 달로 넘기면 주소의 달이 바뀐다', async () => {
    handler = (url) => ({ month: url.searchParams.get('month'), items: [] })
    const router = renderAt('/contests?view=calendar&month=2026-12')

    await userEvent.click(await screen.findByRole('button', { name: '다음 달' }))

    expect(router.state.location.search).toBe('?view=calendar&month=2027-01')
    expect(await screen.findByRole('heading', { name: '2027년 1월' })).toBeInTheDocument()
  })
})

describe('소분류 필터', () => {
  it('대분류를 고르면 소분류가 펼쳐지고, 소분류를 고르면 그 소분류만 찾는다', async () => {
    handler = () => ({ items: [], nextCursor: null, totalCount: 0 })
    const router = renderAt('/contests')
    const panel = await screen.findByRole('complementary', { name: '필터' })

    await userEvent.click(await within(panel).findByRole('button', { name: '과학' }))
    expect(router.state.location.search).toBe('?category=1')

    const sub = within(panel).getByRole('group', { name: '과학 세부 분야' })
    await userEvent.click(within(sub).getByRole('button', { name: '수학' }))
    expect(router.state.location.search).toBe('?category=11')
    expect(within(panel).getByRole('button', { name: '과학' })).toHaveAttribute('aria-pressed', 'true')
  })
})

describe('지난 공모전', () => {
  it('마감된 공모전을 보여 주고 검색어를 주소와 요청에 담는다', async () => {
    handler = () => ({ items: [contest({ status: 'CLOSED', dDay: -3, title: '끝난 대회' })], nextCursor: null, totalCount: 1 })
    const router = renderAt('/contests/past')

    expect(await screen.findByRole('link', { name: /끝난 대회/ })).toHaveTextContent('마감')

    await userEvent.type(screen.getByRole('searchbox'), '과학{Enter}')
    expect(router.state.location.search).toBe('?q=%EA%B3%BC%ED%95%99')
    expect(requests.some((u) => u.pathname === '/api/v1/contests/past' && u.searchParams.get('q') === '과학')).toBe(true)
  })
})

describe('축제 상세', () => {
  it('모르는 값은 지어내지 않고 안내 문구로 보여 준다', async () => {
    handler = () => festivalDetail
    renderAt('/festivals/2')

    expect(await screen.findByRole('heading', { level: 1, name: '청계천의 빛' })).toBeInTheDocument()
    expect(screen.getByText('진행 중')).toBeInTheDocument()
    expect(screen.getByText(/종료일 미정/)).toBeInTheDocument()
    expect(screen.getAllByText('주최 측 공지를 확인하세요').length).toBeGreaterThanOrEqual(4) // 주소, 운영 시간, 입장료, 문의
    expect(screen.getByRole('link', { name: '공식 페이지 보기' })).toHaveAttribute('href', 'https://example.org/f')
  })
})

describe('축제 목록', () => {
  it('주소의 조건으로 찾고, 지도로 갈 때 같은 조건을 넘긴다', async () => {
    handler = (url) => url.pathname === '/api/v1/regions'
      ? [{ code: '11', name: '서울특별시', shortName: '서울', sigungu: [{ code: '11110', name: '종로구' }, { code: '11680', name: '강남구' }] }]
      : { items: [], nextCursor: null, totalCount: 0 }
    renderAt('/festivals/list?from=2027-01-01&to=2027-01-03&sido=11')

    expect(await screen.findByText('이 조건으로 등록된 축제가 없어요')).toBeInTheDocument()
    const call = requests.find((u) => u.pathname === '/api/v1/festivals')!
    expect(Object.fromEntries(call.searchParams)).toMatchObject({ from: '2027-01-01', to: '2027-01-03', sido: '11' })
    expect(screen.getByRole('link', { name: '지도로 보기' })).toHaveAttribute('href', '/festivals?from=2027-01-01&to=2027-01-03&sido=11')
    expect(await screen.findByRole('option', { name: '강남구' })).toBeInTheDocument()
  })
})

describe('축제 상세에서 돌아가기', () => {
  it('목록에서 들어왔으면 같은 조건의 목록으로 돌아간다', async () => {
    handler = (url) => {
      if (url.pathname === '/api/v1/regions') return []
      if (url.pathname === '/api/v1/festivals') return { items: [festivalDetail], nextCursor: null, totalCount: 1 }
      return festivalDetail
    }
    renderAt('/festivals/list?sido=11')

    await userEvent.click(await screen.findByRole('link', { name: /청계천의 빛/ }))

    expect(await screen.findByRole('link', { name: '축제 목록으로 돌아가기' })).toHaveAttribute('href', '/festivals/list?sido=11')
  })

  it('주소를 바로 열었으면 지도로 돌아간다', async () => {
    handler = () => festivalDetail
    renderAt('/festivals/2')

    expect(await screen.findByRole('link', { name: '축제 지도로 돌아가기' })).toHaveAttribute('href', '/festivals')
  })
})

describe('내 주변 축제', () => {
  it('버튼을 누르기 전에는 위치를 묻지 않고, 거절하면 전국 지도로 안내한다', async () => {
    const getCurrentPosition = vi.fn((_ok: PositionCallback, fail: PositionErrorCallback) =>
      fail({ code: 1, PERMISSION_DENIED: 1 } as GeolocationPositionError))
    vi.stubGlobal('navigator', { ...navigator, onLine: true, geolocation: { getCurrentPosition } })
    renderAt('/festivals/nearby')

    const find = await screen.findByRole('button', { name: '내 위치로 찾기' })
    expect(getCurrentPosition).not.toHaveBeenCalled()
    await userEvent.click(find)

    expect(await screen.findByText('위치를 쓸 수 없어요')).toBeInTheDocument()
    expect(screen.getByRole('link', { name: '전국 지도에서 찾기' })).toHaveAttribute('href', '/festivals')
    expect(requests.some((u) => u.pathname.includes('nearby'))).toBe(false)
  })

  it('위치를 받으면 가까운 순 목록을 거리와 함께 보여 준다(지도 키가 없으면 목록만)', async () => {
    handler = () => ({ items: [{ ...festivalDetail, endDate: '2026-12-31', latitude: 37.57, longitude: 126.98, distanceKm: 1.2 }] })
    const getCurrentPosition = vi.fn((ok: PositionCallback) =>
      ok({ coords: { latitude: 37.5665, longitude: 126.978 } } as GeolocationPosition))
    vi.stubGlobal('navigator', { ...navigator, onLine: true, geolocation: { getCurrentPosition } })
    renderAt('/festivals/nearby')

    await userEvent.click(await screen.findByRole('button', { name: '내 위치로 찾기' }))

    expect(await screen.findByRole('link', { name: /청계천의 빛/ })).toHaveTextContent('1.2km')
    expect(await screen.findByText('지도를 불러오지 못해 목록만 보여 드려요.')).toBeInTheDocument()
    const call = requests.find((u) => u.pathname === '/api/v1/festivals/nearby')!
    expect(call.searchParams.get('radiusKm')).toBe('20')
  })
})
