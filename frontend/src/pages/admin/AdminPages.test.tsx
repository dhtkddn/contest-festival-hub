import { render, screen, waitFor, within } from '@testing-library/react'
import userEvent from '@testing-library/user-event'
import { afterEach, beforeEach, describe, expect, it, vi } from 'vitest'
import { createMemoryRouter } from 'react-router'
import { AppProviders } from '../../app/App'
import { routes } from '../../app/router'
import type { Schemas } from '../../shared/api/client'
import { endAdminSession, startAdminSession } from '../../shared/auth/adminSession'
import { resetSessionForTest } from '../../shared/auth/session'

interface Call { method: string; path: string; search: string; body: unknown; auth: string | null; type: string | null }
type Reply = { status?: number; body?: unknown } | undefined

let calls: Call[] = []
let handler: (call: Call) => Reply = () => undefined

const stats: Schemas['Stats'] = {
  members: 12, verifiedMembers: 9, bookmarks: 30, openContests: 4, upcomingFestivals: 6, hiddenContests: 1, hiddenFestivals: 0,
  newFeedback: 2, notificationsSent7d: 5, notificationsFailed7d: 0, deadLinks: 3, usageEvents7d: { DETAIL_VIEW: 40 },
  visitors7d: 21, visitorsTotal: 34, notificationClicks7d: 2, landingsBySource7d: { notify: 2, everytime: 7, none: 12 },
  feedbackByStatus: { NEW: 2, DONE: 1 },
}
const row: Schemas['Row'] = {
  id: 5, title: 'AI 활용 공모전', sub: '과기부', date: '2026-12-20', hidden: false, sample: false, updatedAt: '2026-12-13T09:00:00',
}

beforeEach(() => {
  calls = []
  handler = () => undefined
  vi.stubGlobal('fetch', vi.fn(async (input: Request | string, init?: RequestInit) => {
    const req = input instanceof Request ? input : new Request(input, init)
    const url = new URL(req.url)
    const text = await req.text()
    const type = req.headers.get('Content-Type')
    const call: Call = {
      method: req.method, path: url.pathname, search: url.search, type,
      body: text && type?.includes('json') ? JSON.parse(text) : text || null, auth: req.headers.get('Authorization'),
    }
    calls.push(call)
    const reply = handler(call) ?? defaults(call)
    const status = reply.status ?? 200
    if (status === 204) return new Response(null, { status })
    return new Response(JSON.stringify(reply.body ?? {}), {
      status, headers: { 'Content-Type': status >= 400 ? 'application/problem+json' : 'application/json' },
    })
  }))
})
afterEach(() => {
  endAdminSession()
  vi.unstubAllGlobals()
})

function defaults(call: Call): NonNullable<Reply> {
  if (call.path === '/api/v1/admin/auth/login') return { body: { challengeToken: 'challenge-1' } }
  if (call.path === '/api/v1/admin/auth/totp') return { body: { accessToken: 'admin-token', expiresInSeconds: 1800, email: 'admin@example.org' } }
  if (call.path === '/api/v1/admin/stats') return { body: stats }
  if (call.path === '/api/v1/admin/contests' && call.method === 'GET') return { body: { items: [row], total: 1 } }
  if (call.path.endsWith('/hide')) return { status: 204 }
  if (call.path === '/api/v1/admin/contests' && call.method === 'POST') return { status: 201, body: { id: 9 } }
  if (call.path === '/api/v1/categories' || call.path === '/api/v1/regions') return { body: [] }
  return { body: [] }
}

function renderAt(path: string, loggedIn = true) {
  resetSessionForTest('guest')
  if (loggedIn) startAdminSession({ accessToken: 'admin-token', expiresInSeconds: 1800, email: 'admin@example.org' })
  const router = createMemoryRouter(routes, { initialEntries: [path] })
  render(<AppProviders router={router} />)
}

describe('관리자 로그인', () => {
  it('비밀번호 다음에 6자리 숫자를 묻고, 둘 다 맞아야 화면이 열린다', async () => {
    renderAt('/admin/contests', false)
    await userEvent.type(await screen.findByLabelText('이메일'), 'admin@example.org')
    await userEvent.type(screen.getByLabelText('비밀번호'), 'admin-correct-horse')
    expect(calls.filter((c) => c.path.startsWith('/api/v1/admin'))).toHaveLength(0)
    await userEvent.click(screen.getByRole('button', { name: '다음' }))

    const code = await screen.findByLabelText('인증 앱의 6자리 숫자')
    expect(screen.queryByLabelText('비밀번호')).not.toBeInTheDocument()
    await userEvent.type(code, '12a3456')
    expect(code).toHaveValue('123456')
    await userEvent.click(screen.getByRole('button', { name: '로그인하기' }))

    expect(await screen.findByRole('link', { name: 'AI 활용 공모전' })).toBeInTheDocument()
    const totp = calls.find((c) => c.path === '/api/v1/admin/auth/totp')!
    expect(totp.body).toEqual({ challengeToken: 'challenge-1', code: '123456' })
    expect(calls.find((c) => c.path === '/api/v1/admin/contests')!.auth).toBe('Bearer admin-token')
  })

  it('토큰을 브라우저 저장소에 남기지 않는다', async () => {
    renderAt('/admin')
    await screen.findByRole('heading', { name: '현황' })
    expect(JSON.stringify({ ...localStorage }) + JSON.stringify({ ...sessionStorage }) + document.cookie).not.toContain('admin-token')
  })

  it('틀리면 서버가 준 이유를 보여 주고 화면은 열리지 않는다', async () => {
    handler = (c) => (c.path === '/api/v1/admin/auth/login' ? { status: 401, body: { detail: '이메일이나 비밀번호가 맞지 않아요.' } } : undefined)
    renderAt('/admin', false)
    await userEvent.type(await screen.findByLabelText('이메일'), 'admin@example.org')
    await userEvent.type(screen.getByLabelText('비밀번호'), 'wrong-password')
    await userEvent.click(screen.getByRole('button', { name: '다음' }))
    expect(await screen.findByRole('alert')).toHaveTextContent('이메일이나 비밀번호가 맞지 않아요.')
    expect(screen.queryByRole('heading', { name: '현황' })).not.toBeInTheDocument()
  })

  it('세션이 끝났다는 응답(401)을 받으면 로그인 화면으로 돌아간다', async () => {
    handler = (c) => (c.path === '/api/v1/admin/stats' ? { status: 401, body: { detail: '로그인이 필요해요.' } } : undefined)
    renderAt('/admin')
    expect(await screen.findByRole('heading', { name: '관리자 로그인' })).toBeInTheDocument()
  })
})

describe('관리자 화면', () => {
  it('현황은 서버가 센 숫자를 그대로 보여 준다', async () => {
    renderAt('/admin')
    await screen.findByRole('heading', { name: '현황' })
    expect(within(screen.getByRole('main')).getByRole('link', { name: '죽은 링크' }).closest('div')).toHaveTextContent('3')
    expect(screen.getByText('상세 보기').closest('div')).toHaveTextContent('40')
    expect(screen.getByText('최근 7일 방문자').closest('div')).toHaveTextContent('21')
    expect(screen.getByText('최근 7일 알림 눌러 들어옴').closest('div')).toHaveTextContent('2')
    expect(screen.getByText('반영 완료').closest('div')).toHaveTextContent('1')
    expect(screen.getByText('반영 안 함').closest('div')).toHaveTextContent('0')
    expect(screen.getByText('everytime').closest('div')).toHaveTextContent('7')
  })

  it('목록에서 숨기면 숨김 요청을 보내고 목록을 다시 읽는다', async () => {
    renderAt('/admin/contests')
    await userEvent.click(await screen.findByRole('button', { name: 'AI 활용 공모전 숨기기' }))
    await waitFor(() => expect(calls.some((c) => c.method === 'POST' && c.path === '/api/v1/admin/contests/5/hide')).toBe(true))
    await waitFor(() => expect(calls.filter((c) => c.method === 'GET' && c.path === '/api/v1/admin/contests').length).toBeGreaterThan(1))
  })

  it('공모전 등록: 필수 칸을 채워야 보낼 수 있고, 비운 칸은 null로 간다', async () => {
    renderAt('/admin/contests/new')
    const submit = await screen.findByRole('button', { name: '공모전 등록하기' })
    expect(submit).toBeDisabled()
    await userEvent.type(screen.getByLabelText('공모전 이름 (필수)'), ' 새 공모전 ')
    await userEvent.type(screen.getByLabelText('주최 (필수)'), '시험 주최')
    await userEvent.type(screen.getByLabelText('접수 마감일 (필수)'), '2026-12-31')
    await userEvent.click(screen.getByRole('checkbox', { name: '고등학생' }))
    await userEvent.click(screen.getByRole('button', { name: '링크 더하기' }))
    await userEvent.type(screen.getByLabelText('링크 1 주소 (필수)'), 'https://example.org/apply')
    await userEvent.click(submit)

    await waitFor(() => expect(calls.some((c) => c.method === 'POST' && c.path === '/api/v1/admin/contests')).toBe(true))
    const body = calls.find((c) => c.method === 'POST' && c.path === '/api/v1/admin/contests')!.body as Schemas['ContestInput']
    expect(body.title).toBe('새 공모전')
    expect(body.applyEndDate).toBe('2026-12-31')
    expect(body.targets).toEqual(['HIGH'])
    expect(body.totalPrizeKrw).toBeNull()
    expect(body.applyEndTime).toBeNull()
    expect(body.links).toEqual([{ url: 'https://example.org/apply', kind: 'OFFICIAL_APPLY', primary: true }])
  })

  it('CSV는 검사에 오류가 없을 때만 넣을 수 있다', async () => {
    let errors = ['3번째 줄: 접수 마감 날짜를 읽지 못했어요.']
    handler = (c) => (c.path === '/api/v1/admin/imports/contests'
      ? { body: { total: 2, added: 1, existing: 0, warnings: [], errors, applied: c.search.includes('dryRun=false') && errors.length === 0 } }
      : undefined)
    renderAt('/admin/import')
    const input = await screen.findByLabelText('공모전 CSV 파일')
    await userEvent.upload(input, new File(['공모전 ID,공모전명\nK1,가'], 'contests.csv', { type: 'text/csv' }))
    const apply = screen.getByRole('button', { name: '검사한 파일 넣기' })
    expect(apply).toBeDisabled()
    await userEvent.click(screen.getByRole('button', { name: '검사하기' }))
    expect(await screen.findByText(/접수 마감 날짜를 읽지 못했어요/)).toBeInTheDocument()
    expect(apply).toBeDisabled()
    const sent = calls.find((c) => c.path === '/api/v1/admin/imports/contests')!
    expect(sent.type).toContain('text/csv')
    expect(sent.search).toContain('dryRun=true')
    expect(sent.body).toBe('공모전 ID,공모전명\nK1,가')

    errors = []
    await userEvent.click(screen.getByRole('button', { name: '검사하기' }))
    await waitFor(() => expect(apply).toBeEnabled())
    await userEvent.click(apply)
    expect(await screen.findByText(/넣었어요/)).toBeInTheDocument()
  })
})
