import type { Schemas } from '../api/client'
import { isNativeApp } from '../native/platform'

/**
 * 개인 식별 없는 사용 기록(브리프 3.2절 확인 지표용).
 * 보내는 것은 종류와 짧은 꼬리표뿐이다. 검색어, 이메일, 회원 번호, 주소 전체는 보내지 않는다.
 * anonId는 이 브라우저에서 만든 임의 값이고 로그인 계정과 잇지 않는다.
 */
export type UsageType = Schemas['Event']['type']

type Pending = { type: UsageType; props?: Record<string, string> }

const KEY = 'ylp.anon'
const FLUSH_MS = 3000
const MAX_BATCH = 20
const baseUrl = import.meta.env.VITE_API_BASE_URL || globalThis.location?.origin || ''

let queue: Pending[] = []
let timer: ReturnType<typeof setTimeout> | undefined
let enabled = import.meta.env.MODE !== 'test'

/** 테스트에서만 켜고 끈다. */
export function setTrackingEnabled(on: boolean) {
  enabled = on
  queue = []
  clearTimeout(timer)
  timer = undefined
}

function anonId(): string | undefined {
  try {
    let id = localStorage.getItem(KEY)
    if (!id) {
      id = crypto.randomUUID()
      localStorage.setItem(KEY, id)
    }
    return id
  } catch {
    return undefined // 저장소를 못 쓰는 브라우저(사생활 보호 모드 등)에서는 기록하지 않는다
  }
}

export function track(type: UsageType, props?: Record<string, string>) {
  if (!enabled) return
  queue.push(props ? { type, props } : { type })
  if (queue.length >= MAX_BATCH) flush()
  else timer ??= setTimeout(flush, FLUSH_MS)
}

/** 모아 둔 기록을 보낸다. 실패해도 화면에는 아무 영향이 없고 다시 보내지 않는다. */
export function flush() {
  clearTimeout(timer)
  timer = undefined
  if (queue.length === 0) return
  const events = queue.splice(0, MAX_BATCH)
  const id = anonId()
  if (!id) return
  const body = JSON.stringify({ anonId: id, events })
  const url = `${baseUrl}/api/v1/events`
  try {
    // 화면을 떠나는 중에도 보내지게 한다. 앱에서는 sendBeacon이 기기의 HTTP 기능을 타지 않아
    // 서버(다른 주소)에 닿지 못하고도 성공으로 답하므로 fetch만 쓴다
    if (!isNativeApp() && navigator.sendBeacon?.(url, new Blob([body], { type: 'application/json' }))) return
    void globalThis.fetch(url, { method: 'POST', headers: { 'Content-Type': 'application/json' }, body, keepalive: true }).catch(() => {})
  } catch {
    // 기록은 없어도 된다
  }
}
