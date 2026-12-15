import { render, screen, waitFor, within } from '@testing-library/react'
import userEvent from '@testing-library/user-event'
import { afterEach, beforeEach, describe, expect, it, vi } from 'vitest'
import { createMemoryRouter } from 'react-router'
import { AppProviders } from '../app/App'
import { routes } from '../app/router'
import type { Schemas } from '../shared/api/client'
import { resetSessionForTest } from '../shared/auth/session'

interface Call { method: string; path: string; search: string; body: unknown; auth: string | null }
type Reply = { status?: number; body?: unknown } | undefined

let calls: Call[] = []
let handler: (call: Call) => Reply = () => undefined

const me: Schemas['Me'] = {
  id: 7, email: 'parent@example.org', nickname: null, schoolLevel: null, interestCategoryIds: [], interestRegionCodes: [],
}
const festivalDetail: Schemas['FestivalDetail'] = {
  id: 2, name: '청계천의 빛', sidoCode: '11', sidoName: '서울', sigunguCode: '11140', sigunguName: '중구', place: '청계광장',
  roadAddress: null, jibunAddress: null, latitude: null, longitude: null, startDate: '2026-12-11', endDate: null,
  status: 'ONGOING', daysUntilStart: null, openingHours: null, fee: null, contact: null, organizer: null, note: null,
  source: 'SHEET', sourceUrl: null, lastVerifiedOn: null, isSample: false, links: [],
}

beforeEach(() => {
  calls = []
  handler = () => undefined
  vi.stubGlobal('fetch', vi.fn(async (input: Request | string, init?: RequestInit) => {
    const req = input instanceof Request ? input : new Request(input, init)
    const url = new URL(req.url)
    const text = await req.text()
    const call: Call = {
      method: req.method, path: url.pathname, search: url.search, body: text ? JSON.parse(text) : null,
      auth: req.headers.get('Authorization'),
    }
    calls.push(call)
    const reply = handler(call) ?? defaults(call)
    const status = reply.status ?? 200
    if (status === 204 || status === 202) return new Response(null, { status })
    return new Response(JSON.stringify(reply.body ?? {}), {
      status, headers: { 'Content-Type': status >= 400 ? 'application/problem+json' : 'application/json' },
    })
  }))
})
afterEach(() => vi.unstubAllGlobals())

/** 따로 정하지 않은 주소의 기본 응답: 비회원(재발급 401), 빈 목록. */
function defaults(call: Call): NonNullable<Reply> {
  if (call.path === '/api/v1/auth/refresh') return { status: 401, body: { detail: '다시 로그인해 주세요.' } }
  if (call.path === '/api/v1/categories' || call.path === '/api/v1/regions') return { body: [] }
  if (call.path === '/api/v1/me') return { body: me }
  if (call.path === '/api/v1/me/bookmarks/ids') return { body: { contestIds: [], festivalIds: [] } }
  return { body: {} }
}

function renderAt(path: string, as: 'guest' | 'member' | 'loading' = 'guest') {
  resetSessionForTest(as)
  const router = createMemoryRouter(routes, { initialEntries: [path] })
  render(<AppProviders router={router} />)
  return router
}

const called = (method: string, path: string) => calls.filter((c) => c.method === method && c.path === path)

describe('로그인', () => {
  it('성공하면 내 정보로 가고, 그 뒤 요청에 토큰을 붙인다', async () => {
    handler = (c) => c.path === '/api/v1/auth/login' ? { body: { accessToken: 'token-1', expiresInSeconds: 900 } } : undefined
    const router = renderAt('/login')

    await userEvent.type(await screen.findByLabelText('이메일'), ' parent@example.org ')
    await userEvent.type(screen.getByLabelText('비밀번호'), 'correct-horse')
    await userEvent.click(screen.getByRole('button', { name: '로그인하기' }))

    expect(await screen.findByText('parent@example.org')).toBeInTheDocument()
    expect(router.state.location.pathname).toBe('/me')
    expect(called('POST', '/api/v1/auth/login')[0].body).toEqual({ email: 'parent@example.org', password: 'correct-horse' })
    expect(called('GET', '/api/v1/me')[0].auth).toBe('Bearer token-1')
  })

  it('이메일 인증 전이면 이유를 알리고 인증 메일을 다시 받을 수 있다', async () => {
    handler = (c) => c.path === '/api/v1/auth/login'
      ? { status: 403, body: { detail: '이메일 인증이 아직 끝나지 않았어요. 메일함을 확인해 주세요.', code: 'EMAIL_NOT_VERIFIED' } }
      : c.path === '/api/v1/auth/email-verifications/resend' ? { status: 202 } : undefined
    renderAt('/login')

    await userEvent.type(await screen.findByLabelText('이메일'), 'parent@example.org')
    await userEvent.type(screen.getByLabelText('비밀번호'), 'correct-horse')
    await userEvent.click(screen.getByRole('button', { name: '로그인하기' }))
    expect(await screen.findByText(/이메일 인증이 아직 끝나지 않았어요/)).toBeInTheDocument()

    await userEvent.click(screen.getByRole('button', { name: '인증 메일 다시 받기' }))
    expect(await screen.findByText(/인증 메일을 다시 보냈어요/)).toBeInTheDocument()
    expect(called('POST', '/api/v1/auth/email-verifications/resend')[0].body).toEqual({ email: 'parent@example.org' })
  })

  it('찜 목록에서 로그인하러 가면 로그인 뒤 찜 목록으로 돌아온다', async () => {
    handler = (c) => c.path === '/api/v1/auth/login' ? { body: { accessToken: 'token-1', expiresInSeconds: 900 } }
      : c.path === '/api/v1/me/bookmarks/contests' ? { body: { items: [] } } : undefined
    const router = renderAt('/me/bookmarks')

    expect(await screen.findByText('찜 목록을 보려면 로그인이 필요해요')).toBeInTheDocument()
    await userEvent.click(screen.getByRole('link', { name: '로그인하기' }))
    await userEvent.type(screen.getByLabelText('이메일'), 'parent@example.org')
    await userEvent.type(screen.getByLabelText('비밀번호'), 'correct-horse')
    await userEvent.click(screen.getByRole('button', { name: '로그인하기' }))

    expect(await screen.findByText('찜한 공모전이 아직 없어요')).toBeInTheDocument()
    expect(router.state.location.pathname).toBe('/me/bookmarks')
  })
})

describe('가입', () => {
  it('만 14세 확인과 두 가지 동의를 해야 보낼 수 있고, 보낸 뒤 메일 안내를 보여 준다', async () => {
    handler = (c) => c.path === '/api/v1/auth/signup' ? { status: 202 } : undefined
    renderAt('/signup')

    expect(await screen.findByText(/보호자가 가입한 뒤 내 정보에서 학교급을 자녀에 맞게/)).toBeInTheDocument()
    const submit = screen.getByRole('button', { name: '가입하고 확인 메일 받기' })
    await userEvent.type(screen.getByLabelText('이메일'), 'parent@example.org')
    await userEvent.type(screen.getByLabelText('비밀번호'), 'short')
    await userEvent.type(screen.getByLabelText('비밀번호 확인'), 'short')
    await userEvent.click(screen.getByRole('checkbox', { name: '만 14세 이상이에요.' }))
    await userEvent.click(screen.getByRole('checkbox', { name: '이용약관에 동의해요.' }))
    expect(submit).toBeDisabled()
    await userEvent.click(screen.getByRole('checkbox', { name: '개인정보 처리방침에 동의해요.' }))

    await userEvent.click(submit)
    expect(await screen.findByText('비밀번호는 8자 이상으로 정해 주세요.')).toBeInTheDocument()
    expect(called('POST', '/api/v1/auth/signup')).toHaveLength(0)

    await userEvent.type(screen.getByLabelText('비밀번호'), '-but-longer')
    await userEvent.type(screen.getByLabelText('비밀번호 확인'), '-but-longer')
    await userEvent.click(submit)
    expect(await screen.findByRole('heading', { name: '메일함을 확인해 주세요' })).toBeInTheDocument()
    expect(called('POST', '/api/v1/auth/signup')[0].body).toEqual({
      email: 'parent@example.org', password: 'short-but-longer', over14: true, agreedToTerms: true,
    })
  })

  it('비밀번호 확인이 다르면 알려 주고 보내지 않는다', async () => {
    handler = (c) => c.path === '/api/v1/auth/signup' ? { status: 202 } : undefined
    renderAt('/signup')

    await userEvent.type(await screen.findByLabelText('이메일'), 'parent@example.org')
    await userEvent.type(screen.getByLabelText('비밀번호'), 'long-enough-1')
    // 확인 칸을 비운 채 지나가기만 했을 때는 아직 다르다고 하지 않는다
    await userEvent.click(screen.getByLabelText('비밀번호 확인'))
    await userEvent.tab()
    expect(screen.queryByText('두 비밀번호가 서로 달라요. 다시 확인해 주세요.')).not.toBeInTheDocument()
    await userEvent.type(screen.getByLabelText('비밀번호 확인'), 'long-enough-2')
    await userEvent.click(screen.getByRole('checkbox', { name: '만 14세 이상이에요.' }))
    await userEvent.click(screen.getByRole('checkbox', { name: '이용약관에 동의해요.' }))
    await userEvent.click(screen.getByRole('checkbox', { name: '개인정보 처리방침에 동의해요.' }))
    await userEvent.click(screen.getByRole('button', { name: '가입하고 확인 메일 받기' }))

    expect(await screen.findByText('두 비밀번호가 서로 달라요. 다시 확인해 주세요.')).toBeInTheDocument()
    expect(called('POST', '/api/v1/auth/signup')).toHaveLength(0)

    await userEvent.clear(screen.getByLabelText('비밀번호 확인'))
    await userEvent.type(screen.getByLabelText('비밀번호 확인'), 'long-enough-1')
    await userEvent.click(screen.getByRole('button', { name: '가입하고 확인 메일 받기' }))
    expect(await screen.findByRole('heading', { name: '메일함을 확인해 주세요' })).toBeInTheDocument()
  })

  it('가입 화면 안에서 약관과 처리방침 본문을 스크롤해 읽을 수 있다', async () => {
    renderAt('/signup')

    const terms = await screen.findByRole('region', { name: '이용약관 본문' })
    expect(within(terms).getByText(/주최 측의 공식 공지를 확인해 주세요/)).toBeInTheDocument()
    expect(terms).toHaveAttribute('tabindex', '0')
    // 상자 안의 주소는 새 창으로 열어, 적던 가입 내용이 사라지지 않게 한다
    const inner = within(terms).getAllByRole('link').filter((a) => a.getAttribute('href')?.startsWith('/'))
    expect(inner).toHaveLength(2)
    for (const link of inner) expect(link).toHaveAttribute('target', '_blank')
    // 상자 제목(h2) 아래에 놓이도록 본문 제목은 한 단계 낮춘다
    expect(within(terms).getAllByRole('heading', { level: 3 })).toHaveLength(10)
    expect(within(terms).queryAllByRole('heading', { level: 2 })).toHaveLength(0)
    const privacy = screen.getByRole('region', { name: '개인정보 처리방침 본문' })
    expect(within(privacy).getByText('일본(오사카)')).toBeInTheDocument()
    expect(screen.getByRole('link', { name: '이용약관 크게 보기' })).toHaveAttribute('href', '/terms')
    expect(screen.getByRole('link', { name: '개인정보 처리방침 크게 보기' })).toHaveAttribute('href', '/privacy')
  })
})

describe('이메일 인증 주소', () => {
  it('토큰을 한 번만 보내고 결과를 알려 준다', async () => {
    handler = (c) => c.path === '/api/v1/auth/email-verifications' ? { status: 204 } : undefined
    renderAt('/verify-email?token=abc123')

    expect(await screen.findByRole('heading', { name: '이메일 확인이 끝났어요' })).toBeInTheDocument()
    expect(called('POST', '/api/v1/auth/email-verifications')).toHaveLength(1)
    expect(called('POST', '/api/v1/auth/email-verifications')[0].body).toEqual({ token: 'abc123' })
  })

  it('만료된 주소면 서버의 안내와 다음 할 일을 보여 준다', async () => {
    handler = (c) => c.path === '/api/v1/auth/email-verifications'
      ? { status: 400, body: { detail: '주소가 만료되었거나 이미 사용되었어요. 메일을 다시 받아 주세요.', code: 'TOKEN_INVALID' } } : undefined
    renderAt('/verify-email?token=old')

    expect(await screen.findByText(/주소가 만료되었거나 이미 사용되었어요/)).toBeInTheDocument()
    expect(screen.getByRole('link', { name: '로그인 화면으로' })).toHaveAttribute('href', '/login')
  })
})

describe('내 정보', () => {
  it('비회원에게는 로그인 안내와 보호자 안내를 보여 주고 내 정보를 요청하지 않는다', async () => {
    renderAt('/me')

    expect(await screen.findByText('찜과 내 달력을 쓰려면 로그인이 필요해요')).toBeInTheDocument()
    expect(screen.getByText(/만 14세 미만은 가입 없이 찾아보기만/)).toBeInTheDocument()
    expect(called('GET', '/api/v1/me')).toHaveLength(0)
  })

  it('새로 고침 뒤에는 쿠키로 로그인 상태를 되찾는다', async () => {
    handler = (c) => c.path === '/api/v1/auth/refresh' ? { body: { accessToken: 'restored', expiresInSeconds: 900 } } : undefined
    document.cookie = 'session_hint=1; Path=/'
    renderAt('/me', 'loading')

    expect(await screen.findByText('parent@example.org')).toBeInTheDocument()
    expect(called('POST', '/api/v1/auth/refresh')).toHaveLength(1)
    expect(called('GET', '/api/v1/me')[0].auth).toBe('Bearer restored')
  })

  it('학교급과 관심 지역을 저장한다', async () => {
    handler = (c) => c.path === '/api/v1/regions' ? { body: [{ code: '11', name: '서울특별시', shortName: '서울', sigungu: [] }] }
      : c.method === 'PUT' && c.path === '/api/v1/me' ? { body: { ...me, ...(c.body as object) } } : undefined
    renderAt('/me', 'member')

    await userEvent.click(await screen.findByRole('button', { name: '초등학생' }))
    await userEvent.click(await screen.findByRole('button', { name: '서울' }))
    await userEvent.click(screen.getByRole('button', { name: '저장하기' }))

    expect(await screen.findByText('저장했어요')).toBeInTheDocument()
    expect(called('PUT', '/api/v1/me')[0].body).toEqual({
      nickname: null, schoolLevel: 'ELEMENTARY', interestCategoryIds: [], interestRegionCodes: ['11'],
    })
    expect(localStorage.getItem('yeollimpyo.level')).toBe('ELEMENTARY')
  })

  it('로그인한 적이 없는 기기에서는 재발급을 묻지 않는다', async () => {
    document.cookie = 'session_hint=; Max-Age=0; Path=/'
    renderAt('/me', 'loading')

    expect(await screen.findByText('찜과 내 달력을 쓰려면 로그인이 필요해요')).toBeInTheDocument()
    expect(called('POST', '/api/v1/auth/refresh')).toHaveLength(0)
  })

  it('로그아웃하면 비회원 화면으로 돌아간다', async () => {
    handler = (c) => c.path === '/api/v1/auth/logout' ? { status: 204 } : undefined
    const router = renderAt('/me', 'member')

    await userEvent.click(await screen.findByRole('button', { name: '로그아웃' }))

    await waitFor(() => expect(router.state.location.pathname).toBe('/'))
    expect(called('POST', '/api/v1/auth/logout')).toHaveLength(1)
  })
})

describe('찜 버튼', () => {
  it('비회원이 누르면 요청을 보내지 않고 로그인 안내를 펼친다', async () => {
    handler = (c) => c.path === '/api/v1/festivals/2' ? { body: festivalDetail } : undefined
    renderAt('/festivals/2')

    await userEvent.click(await screen.findByRole('button', { name: '찜하기' }))

    expect(screen.getByText('찜하고 마감 알림을 받으려면 로그인이 필요해요.')).toBeInTheDocument()
    expect(screen.getByRole('link', { name: '로그인하기' })).toBeInTheDocument()
    expect(calls.some((c) => c.path.startsWith('/api/v1/me'))).toBe(false)
  })

  it('회원이 누르면 바로 표시를 바꾸고 서버에 찜을 보낸다. 다시 누르면 푼다', async () => {
    handler = (c) => c.path === '/api/v1/festivals/2' ? { body: festivalDetail }
      : c.path === '/api/v1/me/bookmarks/festivals/2' ? { status: 204 }
      : c.path === '/api/v1/me/bookmarks/ids'
        ? { body: { contestIds: [], festivalIds: called('PUT', '/api/v1/me/bookmarks/festivals/2').length > called('DELETE', '/api/v1/me/bookmarks/festivals/2').length ? [2] : [] } }
        : undefined
    renderAt('/festivals/2', 'member')

    const button = await screen.findByRole('button', { name: '찜하기' })
    await waitFor(() => expect(button).toBeEnabled())
    await userEvent.click(button)
    expect(await screen.findByRole('button', { name: '찜했어요', pressed: true })).toBeInTheDocument()
    expect(called('PUT', '/api/v1/me/bookmarks/festivals/2')[0].auth).toBe('Bearer test-token')

    await userEvent.click(screen.getByRole('button', { name: '찜했어요' }))
    expect(await screen.findByRole('button', { name: '찜하기', pressed: false })).toBeInTheDocument()
    expect(called('DELETE', '/api/v1/me/bookmarks/festivals/2')).toHaveLength(1)
  })

  it('서버가 거절하면 표시를 되돌리고 알린다', async () => {
    handler = (c) => c.path === '/api/v1/festivals/2' ? { body: festivalDetail }
      : c.path === '/api/v1/me/bookmarks/festivals/2' ? { status: 500, body: { detail: '잠시 후 다시 시도해 주세요.' } } : undefined
    renderAt('/festivals/2', 'member')

    const button = await screen.findByRole('button', { name: '찜하기' })
    await waitFor(() => expect(button).toBeEnabled())
    await userEvent.click(button)

    expect(await screen.findByText(/찜을 바꾸지 못했어요/)).toBeInTheDocument()
    expect(screen.getByRole('button', { name: '찜하기', pressed: false })).toBeInTheDocument()
  })
})

describe('내 달력', () => {
  it('주소의 달을 요청하고, 날짜를 누르면 그날 일정만 보여 준다', async () => {
    const items: Schemas['CalendarRow'][] = [
      { type: 'CONTEST', id: 1, title: '과학 탐구 대회', kind: 'PRELIM', label: '예선', startDate: '2026-12-28', endDate: '2027-01-03', time: null },
      { type: 'FESTIVAL', id: 2, title: '해넘이 축제', kind: 'FESTIVAL', label: '축제', startDate: '2026-12-30', endDate: '2027-01-02', time: null },
      { type: 'CONTEST', id: 1, title: '과학 탐구 대회', kind: 'FINAL', label: '본선', startDate: '2027-01-10', endDate: null, time: '14:00:00' },
    ]
    handler = (c) => c.path === '/api/v1/me/calendar' ? { body: { month: '2027-01', items } } : undefined
    renderAt('/me/calendar?month=2027-01', 'member')

    expect(await screen.findByRole('heading', { name: '2027년 1월' })).toBeInTheDocument()
    expect(await screen.findByText('해넘이 축제')).toBeInTheDocument()
    expect(called('GET', '/api/v1/me/calendar')[0].search).toBe('?month=2027-01')
    // 달을 넘어온 일정은 1월에 걸친 날에만 놓인다
    expect(screen.getByRole('button', { name: '1월 2일, 일정 2건' })).toBeEnabled()
    expect(screen.getByRole('button', { name: '1월 4일, 일정 0건' })).toBeDisabled()
    // 숫자는 시작하는 날(이어져 온 것은 1일)에만 적는다
    expect(screen.getByRole('button', { name: '1월 1일, 일정 2건' })).toHaveTextContent('2건')
    expect(screen.getByRole('button', { name: '1월 2일, 일정 2건' })).not.toHaveTextContent('건')

    await userEvent.click(screen.getByRole('button', { name: '1월 10일, 일정 1건' }))
    expect(screen.getByText('본선')).toBeInTheDocument()
    expect(screen.queryByText('해넘이 축제')).not.toBeInTheDocument()
    expect(screen.getByRole('link', { name: /과학 탐구 대회/ })).toHaveAttribute('href', '/contests/1')
  })
})
