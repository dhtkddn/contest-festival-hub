import { render, screen, waitFor } from '@testing-library/react'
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
const settings: Schemas['NotificationSettings'] = {
  pushEnabled: true, emailEnabled: true, d7: false, d3: true, d1: true, d0: false, festivalEve: true,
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
  if (call.path === '/api/v1/me/notification-settings') return { body: call.method === 'PUT' ? call.body : settings }
  if (call.path === '/api/v1/me/bookmarks/ids') return { body: { contestIds: [], festivalIds: [] } }
  return { body: {} }
}

function renderAt(path: string, as: 'guest' | 'member' | 'loading' = 'guest') {
  resetSessionForTest(as)
  const router = createMemoryRouter(routes, { initialEntries: [path] })
  render(<AppProviders router={router} />)
}

describe('알림 설정 (내 정보)', () => {
  it('기본값을 보여 주고, 바꾼 값 전체를 저장한다', async () => {
    renderAt('/me', 'member')
    const d7 = await screen.findByRole('button', { name: '7일 전' })
    expect(d7).toHaveAttribute('aria-pressed', 'false')
    expect(screen.getByRole('button', { name: '3일 전' })).toHaveAttribute('aria-pressed', 'true')
    expect(screen.getByRole('button', { name: '이메일' })).toHaveAttribute('aria-pressed', 'true')

    await userEvent.click(d7)
    await userEvent.click(screen.getByRole('button', { name: '이메일' }))
    await userEvent.click(screen.getByRole('button', { name: '알림 설정 저장하기' }))

    await waitFor(() => expect(calls.some((c) => c.method === 'PUT' && c.path === '/api/v1/me/notification-settings')).toBe(true))
    const put = calls.find((c) => c.method === 'PUT' && c.path === '/api/v1/me/notification-settings')!
    expect(put.body).toEqual({ ...settings, d7: true, emailEnabled: false })
    expect(put.auth).toMatch(/^Bearer /)
  })
})

describe('수신 거부', () => {
  it('들어오는 것만으로는 끄지 않고, 단추를 눌러야 끈다', async () => {
    renderAt('/unsubscribe?token=7.abc')
    await screen.findByRole('heading', { name: '이메일 알림을 끌까요?' })
    expect(calls.some((c) => c.path === '/api/v1/notifications/unsubscribe')).toBe(false)

    handler = (c) => (c.path === '/api/v1/notifications/unsubscribe' ? { status: 204 } : undefined)
    await userEvent.click(screen.getByRole('button', { name: '이메일 알림 끄기' }))

    await screen.findByRole('heading', { name: '이메일 알림을 껐어요' })
    expect(calls.find((c) => c.path === '/api/v1/notifications/unsubscribe')?.body).toEqual({ token: '7.abc' })
  })

  it('토큰이 없으면 요청하지 않고 안내한다', async () => {
    renderAt('/unsubscribe')
    await screen.findByRole('heading', { name: '주소가 올바르지 않아요' })
    expect(screen.queryByRole('button', { name: '이메일 알림 끄기' })).toBeNull()
  })

  it('서버가 거절하면 그 이유를 보여 준다', async () => {
    handler = (c) => (c.path === '/api/v1/notifications/unsubscribe'
      ? { status: 400, body: { detail: '주소가 올바르지 않아요. 메일의 주소를 다시 눌러 주세요.' } } : undefined)
    renderAt('/unsubscribe?token=bad')
    await userEvent.click(await screen.findByRole('button', { name: '이메일 알림 끄기' }))
    expect(await screen.findByRole('alert')).toHaveTextContent('메일의 주소를 다시 눌러 주세요')
  })
})

describe('의견 보내기', () => {
  it('로그인 없이 한 줄 의견과 선택형 답을 보낸다', async () => {
    handler = (c) => (c.path === '/api/v1/feedback' ? { status: 204 } : undefined)
    renderAt('/feedback')
    const send = await screen.findByRole('button', { name: '의견 보내기' })
    expect(send).toBeDisabled()

    await userEvent.click(screen.getByRole('button', { name: '일부만 찾았어요' }))
    await userEvent.type(screen.getByLabelText('불편했던 점이나 바라는 점'), '초등 필터가 편해요')
    await userEvent.click(send)

    await screen.findByRole('heading', { name: '의견을 받았어요' })
    const call = calls.find((c) => c.path === '/api/v1/feedback')!
    expect(call.body).toEqual({ message: '초등 필터가 편해요', found: 'PARTLY' })
    expect(call.auth).toBeNull()
  })

  it('너무 자주 보내면 서버의 안내를 보여 주고 쓴 글은 남긴다', async () => {
    handler = (c) => (c.path === '/api/v1/feedback'
      ? { status: 429, body: { detail: '요청이 너무 많아요. 잠시 후 다시 시도해 주세요.' } } : undefined)
    renderAt('/feedback')
    await userEvent.type(await screen.findByLabelText('불편했던 점이나 바라는 점'), '또 보내요')
    await userEvent.click(screen.getByRole('button', { name: '의견 보내기' }))

    expect(await screen.findByRole('alert')).toHaveTextContent('요청이 너무 많아요')
    expect(screen.getByLabelText('불편했던 점이나 바라는 점')).toHaveValue('또 보내요')
  })
})

describe('화면 아래 링크', () => {
  it('어느 화면에서나 의견 보내기로 갈 수 있다', async () => {
    renderAt('/login')
    expect(await screen.findByRole('link', { name: '의견 보내기' })).toHaveAttribute('href', '/feedback')
  })
})
