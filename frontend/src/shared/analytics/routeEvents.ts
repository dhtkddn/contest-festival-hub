import type { UsageType } from './track'

export type Place = { pathname: string; search: string }
type Hit = { type: UsageType; props: Record<string, string> }

const LISTS: Record<string, string> = { '/contests': 'contests', '/festivals': 'festivals', '/festivals/list': 'festivals' }

function detailKind(pathname: string): string | undefined {
  return /^\/(contests|festivals)\/\d+$/.exec(pathname)?.[1]
}

/** 필터 이름만 꺼낸다. 값(검색어 등)은 기록하지 않는다. */
function changedKeys(before: string, after: string): string[] {
  const a = new URLSearchParams(before)
  const b = new URLSearchParams(after)
  const keys = new Set([...a.keys(), ...b.keys()])
  return [...keys].filter((k) => !k.startsWith('utm_') && a.getAll(k).join(',') !== b.getAll(k).join(',')).sort()
}

/** 화면 이동 한 번을 사용 기록으로 바꾼다. 기록할 것이 없으면 undefined. */
export function routeEvent(previous: Place | undefined, current: Place): Hit | undefined {
  const list = LISTS[current.pathname]
  if (list) {
    if (previous?.pathname !== current.pathname) return { type: 'LIST_VIEW', props: { kind: list } }
    const keys = changedKeys(previous.search, current.search)
    return keys.length > 0 ? { type: 'FILTER_APPLY', props: { kind: list, filter: keys.join(',').slice(0, 100) } } : undefined
  }
  const kind = detailKind(current.pathname)
  if (kind && previous?.pathname !== current.pathname) {
    const from = previous && LISTS[previous.pathname] ? 'list' : previous ? 'other' : 'direct'
    return { type: 'DETAIL_VIEW', props: { kind, from } }
  }
  return undefined
}

/** 바깥으로 나가는 링크를 눌렀을 때의 기록. 어느 사이트로 갔는지는 남기지 않는다. */
export function outboundEvent(pathname: string): Hit {
  return { type: 'OUTBOUND_CLICK', props: { kind: detailKind(pathname) ?? 'other' } }
}

const TAG = /^[a-z0-9_-]{1,30}$/

function tag(value: string | null): string | undefined {
  if (value === null || value === '') return undefined
  const lower = value.toLowerCase()
  return TAG.test(lower) ? lower : 'other'
}

/**
 * 서비스에 들어온 순간의 기록. 링크에 붙은 출처 표시(utm_source, utm_medium)만 남긴다(docs/launch-plan.md의 규칙).
 * 처음 화면을 열 때 한 번, 그리고 앱에서 알림을 눌러 표시가 붙은 주소로 옮겨 올 때 남긴다.
 */
export function landingEvent(previous: Place | undefined, current: Place): Hit | undefined {
  const now = new URLSearchParams(current.search)
  const source = tag(now.get('utm_source'))
  if (previous) {
    const before = new URLSearchParams(previous.search).get('utm_source')
    if (!source || before === now.get('utm_source')) return undefined
  }
  const medium = tag(now.get('utm_medium'))
  return { type: 'LANDING', props: { source: source ?? 'none', ...(medium ? { medium } : {}) } }
}
