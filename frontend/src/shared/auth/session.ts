import { useSyncExternalStore } from 'react'
import { isNativeApp } from '../native/platform'

/**
 * 로그인 상태(ADR-0020). 액세스 토큰은 메모리에만 둔다(저장소에 넣지 않는다).
 * 새로 고침하면 사라지므로, 앱을 열 때 쿠키의 리프레시 토큰으로 한 번 되찾는다.
 */
export type SessionStatus = 'loading' | 'guest' | 'member'

interface State {
  status: SessionStatus
  accessToken: string | null
  /** 액세스 토큰이 끝나는 시각(ms) */
  expiresAt: number
}

interface TokenResponse {
  accessToken?: string
  expiresInSeconds?: number
}

const baseUrl = import.meta.env.VITE_API_BASE_URL || globalThis.location?.origin || ''
/** 만료 직전의 토큰으로 요청하지 않도록 이만큼 일찍 바꾼다 */
const REFRESH_MARGIN_MS = 30_000
const RETRY_DELAY_MS = 400

/** 로그인하면 서버가 심는 표시 쿠키(비밀 아님). 없으면 재발급을 불러 볼 필요가 없다. */
const HINT_COOKIE = 'session_hint'

function hasSessionHint(): boolean {
  // 앱에서는 쿠키가 기기 저장소에 있어 화면에서 보이지 않는다. 한 번 물어본다(없으면 401로 끝난다)
  if (isNativeApp()) return true
  return typeof document !== 'undefined' && document.cookie.split('; ').some((c) => c.startsWith(`${HINT_COOKIE}=`))
}

function dropSessionHint() {
  if (typeof document !== 'undefined') document.cookie = `${HINT_COOKIE}=; Max-Age=0; Path=/; SameSite=Strict`
}

const GUEST: State = { status: 'guest', accessToken: null, expiresAt: 0 }

let state: State = { status: 'loading', accessToken: null, expiresAt: 0 }
const listeners = new Set<() => void>()
let refreshing: Promise<boolean> | null = null
/** 로그아웃할 때마다 올린다. 그 전에 시작한 재발급의 응답은 버린다 */
let epoch = 0

function set(next: State) {
  state = next
  listeners.forEach((l) => l())
}

function accept(body: TokenResponse): boolean {
  if (!body.accessToken) return false
  set({ status: 'member', accessToken: body.accessToken, expiresAt: Date.now() + (body.expiresInSeconds ?? 0) * 1000 })
  return true
}

async function postRefresh(): Promise<Response> {
  return globalThis.fetch(`${baseUrl}/api/v1/auth/refresh`, { method: 'POST', credentials: 'include' })
}

/**
 * 리프레시 쿠키로 새 액세스 토큰을 받는다. 같은 탭에서 동시에 여러 번 불러도 요청은 하나만 나간다.
 * 다른 탭이 방금 같은 쿠키를 썼으면 401이 오는데, 그 탭이 받은 새 쿠키로 한 번 더 해 본다.
 */
export function refreshSession(): Promise<boolean> {
  refreshing ??= (async () => {
    const startedAt = epoch
    try {
      let res = await postRefresh()
      // 앱을 여는 중(탭 두 개가 함께 복원될 때)에도 같은 일이 생기므로 상태와 관계없이 한 번 더 해 본다
      if (res.status === 401) {
        await new Promise((r) => setTimeout(r, RETRY_DELAY_MS))
        res = await postRefresh()
      }
      const body = res.ok ? ((await res.json()) as TokenResponse) : null
      if (startedAt !== epoch) return false // 그 사이 로그아웃했다. 늦게 온 응답으로 다시 로그인되지 않게 한다
      if (body && accept(body)) return true
      if (res.status === 401) dropSessionHint() // 끝난 세션이면 다음부터는 묻지 않는다
      // 401: 로그인한 적이 없거나 끝났다. 그 밖의 오류(서버·연결)여도 지금은 비회원 화면을 보여 준다
      set(GUEST)
      return false
    } catch {
      if (startedAt === epoch) set(GUEST)
      return false
    } finally {
      refreshing = null
    }
  })()
  return refreshing
}

/** 로그인 응답을 받아 회원 상태로 바꾼다. */
export function startSession(body: TokenResponse) {
  accept(body)
}

/** 진행 중인 재발급이 끝날 때까지 기다린다. 로그아웃은 새 쿠키가 도착한 뒤에 보내야 그 쿠키까지 지워진다. */
export async function whenRefreshSettled(): Promise<void> {
  await refreshing?.catch(() => undefined)
}

export function endSession() {
  epoch += 1
  dropSessionHint()
  set(GUEST)
}

/** 앱을 열 때 한 번 부른다. 로그인한 적이 없는 기기면 서버에 묻지 않고 바로 비회원으로 둔다. */
export function restoreSession(): Promise<boolean> {
  if (state.status !== 'loading') return Promise.resolve(state.status === 'member')
  if (!hasSessionHint()) {
    set(GUEST)
    return Promise.resolve(false)
  }
  return refreshSession()
}

/** 요청에 붙일 토큰. 곧 끝나면 먼저 새로 받는다. 비회원이면 null. */
export async function freshAccessToken(): Promise<string | null> {
  if (state.status === 'loading') await restoreSession()
  if (state.status !== 'member') return null
  if (Date.now() > state.expiresAt - REFRESH_MARGIN_MS) await refreshSession()
  return state.accessToken
}

export function sessionStatus(): SessionStatus {
  return state.status
}

function subscribe(listener: () => void) {
  listeners.add(listener)
  return () => listeners.delete(listener)
}

/** 화면 밖(앱 푸시 등록)에서 로그인 상태 변화를 듣는다. */
export function subscribeSession(listener: () => void): () => void {
  return subscribe(listener)
}

export function useSession(): SessionStatus {
  return useSyncExternalStore(subscribe, sessionStatus, sessionStatus)
}

/** 테스트 전용: 상태를 처음으로 돌린다. */
export function resetSessionForTest(status: SessionStatus = 'loading') {
  refreshing = null
  epoch += 1
  set({ status, accessToken: status === 'member' ? 'test-token' : null, expiresAt: status === 'member' ? Date.now() + 900_000 : 0 })
}
