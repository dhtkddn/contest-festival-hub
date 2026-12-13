import { useSyncExternalStore } from 'react'

/**
 * 관리자 로그인 상태(ADR-0022). 토큰은 메모리에만 둔다. 새로 고침하면 다시 로그인한다.
 * 재발급이 없어서 30분 뒤에는 끝난다. 회원 세션(session.ts)과 섞이지 않게 따로 둔다.
 */
interface AdminState {
  accessToken: string
  email: string
  /** 토큰이 끝나는 시각(ms) */
  expiresAt: number
}

let state: AdminState | null = null
let timer: ReturnType<typeof setTimeout> | undefined
const listeners = new Set<() => void>()

function set(next: AdminState | null) {
  state = next
  clearTimeout(timer)
  // 끝나는 시각이 되면 화면도 바로 로그인으로 돌린다
  if (next) timer = setTimeout(() => set(null), Math.max(0, next.expiresAt - Date.now()))
  listeners.forEach((l) => l())
}

export function startAdminSession(body: { accessToken: string; email: string; expiresInSeconds: number }) {
  set({ accessToken: body.accessToken, email: body.email, expiresAt: Date.now() + body.expiresInSeconds * 1000 })
}

export function endAdminSession() {
  if (state) set(null)
}

export function adminToken(): string | null {
  if (state && Date.now() >= state.expiresAt) set(null)
  return state?.accessToken ?? null
}

function email(): string | null {
  return state?.email ?? null
}

function subscribe(listener: () => void) {
  listeners.add(listener)
  return () => listeners.delete(listener)
}

/** 로그인한 관리자의 이메일. 아니면 null. */
export function useAdminEmail(): string | null {
  return useSyncExternalStore(subscribe, email, email)
}
