import { afterEach, beforeEach, describe, expect, it, vi } from 'vitest'
import { endSession, refreshSession, resetSessionForTest, restoreSession, sessionStatus } from './session'

const ok = () => new Response(JSON.stringify({ accessToken: 'new-token', expiresInSeconds: 900 }), { status: 200 })
const unauthorized = () => new Response('{}', { status: 401 })
const hasHint = () => document.cookie.includes('session_hint=')

beforeEach(() => {
  document.cookie = 'session_hint=1; Path=/'
  resetSessionForTest('loading')
})
afterEach(() => vi.unstubAllGlobals())

describe('세션 되찾기', () => {
  it('다른 탭이 방금 쿠키를 써서 401이 와도, 새 쿠키로 한 번 더 해서 로그인 상태를 지킨다', async () => {
    const fetch = vi.fn().mockResolvedValueOnce(unauthorized()).mockResolvedValueOnce(ok())
    vi.stubGlobal('fetch', fetch)

    expect(await restoreSession()).toBe(true)

    expect(fetch).toHaveBeenCalledTimes(2)
    expect(sessionStatus()).toBe('member')
    expect(hasHint()).toBe(true)
  })

  it('두 번 다 401이면 비회원으로 두고 표시 쿠키를 지운다', async () => {
    vi.stubGlobal('fetch', vi.fn().mockImplementation(async () => unauthorized()))

    expect(await restoreSession()).toBe(false)

    expect(sessionStatus()).toBe('guest')
    expect(hasHint()).toBe(false)
  })

  it('서버 오류나 연결 끊김에는 표시 쿠키를 지우지 않는다(다음에 다시 물어본다)', async () => {
    vi.stubGlobal('fetch', vi.fn().mockRejectedValue(new TypeError('network')))

    expect(await restoreSession()).toBe(false)

    expect(sessionStatus()).toBe('guest')
    expect(hasHint()).toBe(true)
  })

  it('같은 탭에서 동시에 불러도 요청은 하나만 나간다', async () => {
    const fetch = vi.fn().mockImplementation(async () => ok())
    vi.stubGlobal('fetch', fetch)

    await Promise.all([refreshSession(), refreshSession(), refreshSession()])

    expect(fetch).toHaveBeenCalledTimes(1)
  })

  it('재발급을 기다리는 사이 로그아웃하면, 늦게 온 응답으로 다시 로그인되지 않는다', async () => {
    let respond: (r: Response) => void = () => undefined
    vi.stubGlobal('fetch', vi.fn().mockImplementation(() => new Promise<Response>((resolve) => { respond = resolve })))
    resetSessionForTest('member')

    const pending = refreshSession()
    endSession()
    respond(ok())

    expect(await pending).toBe(false)
    expect(sessionStatus()).toBe('guest')
  })
})
