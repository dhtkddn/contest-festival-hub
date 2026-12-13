/** 축제 지도·목록이 함께 쓰는 조건. 주소(URL)에 담는다(FE-03, FE-05). */
export type PeriodKey = 'all' | 'weekend' | 'this-month' | 'next-month' | 'custom'

export interface FestivalFilters {
  sido: string | null
  sigungu: string | null
  period: PeriodKey
  /** period가 custom일 때만 */
  from: string | null
  to: string | null
}

export const EMPTY_FESTIVAL_FILTERS: FestivalFilters = { sido: null, sigungu: null, period: 'all', from: null, to: null }

export const PERIOD_LABEL: Record<PeriodKey, string> = {
  all: '오늘부터 전부',
  weekend: '이번 주말',
  'this-month': '이번 달',
  'next-month': '다음 달',
  custom: '직접 선택',
}

const pad = (n: number) => String(n).padStart(2, '0')
const iso = (d: Date) => `${d.getUTCFullYear()}-${pad(d.getUTCMonth() + 1)}-${pad(d.getUTCDate())}`
const utc = (date: string) => new Date(`${date}T00:00:00Z`)

/** 날짜만 다루므로 UTC 자정으로 계산한다(기기 시간대와 무관). */
export function addDays(date: string, days: number): string {
  const d = utc(date)
  d.setUTCDate(d.getUTCDate() + days)
  return iso(d)
}

/** 한국 날짜 기준 오늘(YYYY-MM-DD). */
export function todayInSeoul(now: Date = new Date()): string {
  return new Intl.DateTimeFormat('sv-SE', { timeZone: 'Asia/Seoul' }).format(now)
}

/**
 * 고른 기간 → API의 from, to. 서버는 이 기간과 하루라도 겹치는 축제를 준다.
 * "이번 주말" 같은 값은 주소에 이름으로 남겨서, 나중에 같은 주소를 열어도 그때의 주말을 보여 준다.
 */
export function periodRange(f: Pick<FestivalFilters, 'period' | 'from' | 'to'>, today: string): { from: string; to: string | null } {
  const t = utc(today)
  switch (f.period) {
    case 'weekend': {
      const day = t.getUTCDay() // 0 일요일
      if (day === 0) return { from: today, to: today }
      const saturday = addDays(today, 6 - day)
      return { from: saturday, to: addDays(saturday, 1) }
    }
    case 'this-month':
      return { from: today, to: iso(new Date(Date.UTC(t.getUTCFullYear(), t.getUTCMonth() + 1, 0))) }
    case 'next-month':
      return {
        from: iso(new Date(Date.UTC(t.getUTCFullYear(), t.getUTCMonth() + 1, 1))),
        to: iso(new Date(Date.UTC(t.getUTCFullYear(), t.getUTCMonth() + 2, 0))),
      }
    case 'custom':
      // 시작이 비었으면 오늘부터. 끝이 이미 지난 날이면 서버가 거절하므로 그 날 하루로 맞춘다
      return { from: f.from ?? (f.to && f.to < today ? f.to : today), to: f.to }
    default:
      return { from: today, to: null }
  }
}

const PRESETS: PeriodKey[] = ['weekend', 'this-month', 'next-month']

function validDate(value: string | null): string | null {
  if (!value || !/^\d{4}-\d{2}-\d{2}$/.test(value)) return null
  const d = utc(value)
  return !Number.isNaN(d.getTime()) && iso(d) === value ? value : null
}

const code = (value: string | null, length: number) => (value && new RegExp(`^\\d{${length}}$`).test(value) ? value : null)

/** 주소의 값은 사용자가 고칠 수 있으므로 형식이 맞는 것만 받는다. */
export function parseFestivalFilters(params: URLSearchParams): FestivalFilters {
  const sido = code(params.get('sido'), 2)
  const sigungu = sido ? code(params.get('sigungu'), 5) : null
  const preset = PRESETS.find((p) => p === params.get('period'))
  if (preset) return { sido, sigungu, period: preset, from: null, to: null }
  const from = validDate(params.get('from'))
  let to = validDate(params.get('to'))
  if (from && to && to < from) to = null
  if (from || to) return { sido, sigungu, period: 'custom', from, to }
  return { sido, sigungu, period: 'all', from: null, to: null }
}

export function toFestivalParams(f: FestivalFilters): URLSearchParams {
  const p = new URLSearchParams()
  if (f.period === 'custom') {
    if (f.from) p.set('from', f.from)
    if (f.to) p.set('to', f.to)
  } else if (f.period !== 'all') {
    p.set('period', f.period)
  }
  if (f.sido) p.set('sido', f.sido)
  if (f.sido && f.sigungu) p.set('sigungu', f.sigungu)
  return p
}
