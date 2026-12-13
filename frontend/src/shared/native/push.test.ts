import { afterEach, beforeEach, describe, expect, it, vi } from 'vitest'
import { resetSessionForTest } from '../auth/session'
import { safeAppPath } from './safeAppPath'

const native = vi.hoisted(() => ({ on: true }))
const fake = vi.hoisted(() => {
  const listeners: Record<string, (arg: never) => void> = {}
  return {
    listeners,
    permission: 'prompt' as string,
    afterRequest: 'granted' as string,
    checkPermissions: vi.fn(),
    requestPermissions: vi.fn(),
    register: vi.fn(),
    addListener: vi.fn(),
  }
})

vi.mock('@capacitor/core', () => ({ Capacitor: { isNativePlatform: () => native.on } }))
vi.mock('@capacitor/push-notifications', () => ({ PushNotifications: fake }))

import { askPushAfterBookmark, attachPushListeners, forgetPushToken, resetPushForTest, resumePush } from './push'

let calls: { method: string; path: string; body: unknown; auth: string | null }[] = []

beforeEach(() => {
  native.on = true
  fake.permission = 'prompt'
  fake.afterRequest = 'granted'
  fake.checkPermissions.mockReset().mockImplementation(async () => ({ receive: fake.permission }))
  fake.requestPermissions.mockReset().mockImplementation(async () => ({ receive: fake.afterRequest }))
  fake.register.mockReset().mockResolvedValue(undefined)
  fake.addListener.mockReset().mockImplementation(async (name: string, fn: (arg: never) => void) => {
    fake.listeners[name] = fn
    return { remove: async () => undefined }
  })
  resetPushForTest()
  resetSessionForTest('member')
  vi.stubEnv('VITE_PUSH_ENABLED', 'true')
  calls = []
  vi.stubGlobal('fetch', vi.fn(async (input: Request) => {
    const text = await input.text()
    calls.push({ method: input.method, path: new URL(input.url).pathname, body: text ? JSON.parse(text) : null, auth: input.headers.get('Authorization') })
    return new Response(null, { status: 204 })
  }))
})
afterEach(() => {
  vi.unstubAllGlobals()
  vi.unstubAllEnvs()
})

describe('알림이 가리키는 경로', () => {
  it('이 앱 안의 경로만 받는다', () => {
    expect(safeAppPath('/contests/12')).toBe('/contests/12')
    expect(safeAppPath('/me/calendar?month=2026-12')).toBe('/me/calendar?month=2026-12')
    expect(safeAppPath('/festivals/3')).toBe('/festivals/3')
    expect(safeAppPath('/')).toBe('/')
    for (const bad of ['https://evil.example/', '//evil.example', 'javascript:alert(1)', '/\\evil.example', '', undefined, 12, '/admin', '/Admin/contests', '/%61dmin', '/unknown', '/contests/../admin', '/' + 'a'.repeat(300)]) {
      expect(safeAppPath(bad)).toBeNull()
    }
  })
})

describe('앱 푸시', () => {
  it('웹에서는 아무것도 하지 않는다', async () => {
    native.on = false
    await askPushAfterBookmark()
    await resumePush()
    await attachPushListeners(() => undefined)
    expect(fake.checkPermissions).not.toHaveBeenCalled()
    expect(fake.addListener).not.toHaveBeenCalled()
  })

  it('처음 찜했을 때 권한을 묻고, 허용하면 등록한다', async () => {
    await askPushAfterBookmark()
    expect(fake.requestPermissions).toHaveBeenCalledTimes(1)
    expect(fake.register).toHaveBeenCalledTimes(1)
  })

  it('거절한 사람에게 다시 묻지 않는다', async () => {
    fake.permission = 'denied'
    await askPushAfterBookmark()
    expect(fake.requestPermissions).not.toHaveBeenCalled()
    expect(fake.register).not.toHaveBeenCalled()
  })

  it('한 번 거절한 사람(Android가 "설명 후 다시 물을 수 있음"으로 알려 주는 상태)에게도 다시 묻지 않는다', async () => {
    fake.permission = 'prompt-with-rationale'
    await askPushAfterBookmark()
    expect(fake.requestPermissions).not.toHaveBeenCalled()
    expect(fake.register).not.toHaveBeenCalled()
  })

  it('Firebase 설정 없이 만든 앱에서는 권한도 묻지 않고 등록도 하지 않는다(등록을 부르면 앱이 꺼진다)', async () => {
    vi.stubEnv('VITE_PUSH_ENABLED', '')
    await askPushAfterBookmark()
    fake.permission = 'granted'
    await resumePush()
    expect(fake.requestPermissions).not.toHaveBeenCalled()
    expect(fake.register).not.toHaveBeenCalled()
  })

  it('물었는데 거절하면 등록하지 않는다', async () => {
    fake.afterRequest = 'denied'
    await askPushAfterBookmark()
    expect(fake.register).not.toHaveBeenCalled()
  })

  it('앱을 다시 열 때는 묻지 않고, 이미 허용한 기기만 다시 등록한다', async () => {
    await resumePush()
    expect(fake.requestPermissions).not.toHaveBeenCalled()
    expect(fake.register).not.toHaveBeenCalled()
    fake.permission = 'granted'
    await resumePush()
    expect(fake.register).toHaveBeenCalledTimes(1)
  })

  it('받은 토큰을 로그인한 회원의 것으로 서버에 등록하고, 로그아웃 전에 지운다', async () => {
    await attachPushListeners(() => undefined)
    fake.listeners.registration({ value: 'device-token-1' } as never)
    await vi.waitFor(() => expect(calls).toHaveLength(1))
    expect(calls[0]).toMatchObject({ method: 'POST', path: '/api/v1/me/device-tokens', body: { token: 'device-token-1', platform: 'ANDROID' }, auth: 'Bearer test-token' })

    await forgetPushToken()
    expect(calls[1]).toMatchObject({ method: 'DELETE', path: '/api/v1/me/device-tokens', body: { token: 'device-token-1' } })
  })

  it('로그인하지 않았으면 토큰을 서버에 보내지 않는다', async () => {
    resetSessionForTest('guest')
    await attachPushListeners(() => undefined)
    fake.listeners.registration({ value: 'device-token-1' } as never)
    await new Promise((r) => setTimeout(r, 10))
    expect(calls).toHaveLength(0)
  })

  it('알림을 누르면 실린 경로로 가고, 이상한 경로면 내 달력으로 간다', async () => {
    const navigate = vi.fn()
    await attachPushListeners(navigate)
    fake.listeners.pushNotificationActionPerformed({ notification: { data: { path: '/contests/12' } } } as never)
    fake.listeners.pushNotificationActionPerformed({ notification: { data: { path: 'https://evil.example/' } } } as never)
    fake.listeners.pushNotificationActionPerformed({ notification: {} } as never)
    expect(navigate.mock.calls.map((c) => c[0])).toEqual(['/contests/12', '/me/calendar', '/me/calendar'])
  })

  it('듣기는 한 번만 붙인다', async () => {
    await attachPushListeners(() => undefined)
    await attachPushListeners(() => undefined)
    expect(fake.addListener).toHaveBeenCalledTimes(3)
  })
})
