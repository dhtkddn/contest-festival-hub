/**
 * 접수 상태·D-day 계산. 서버(ContestPeriod)가 주는 값을 쓰는 것이 원칙이고,
 * 이 함수는 화면에서 다시 계산해야 할 때(달력, 오래 열어 둔 화면)만 쓴다.
 * 규칙과 경계 사례는 shared/contest-period-cases.json 하나로 서버와 함께 검증한다(ADR-0002).
 * 한국은 서머타임이 없으므로 +09:00 고정으로 계산한다.
 */
export type ContestStatus = 'UPCOMING' | 'OPEN' | 'CLOSED'

export interface ContestPeriod {
  /** 'YYYY-MM-DD' 또는 오프셋이 붙은 ISO 시각. 없으면 등록 때부터 접수 중 */
  applyStart: string | null
  /** 'YYYY-MM-DD' (한국 날짜) */
  applyEndDate: string
  /** 'HH:mm' 또는 'HH:mm:ss'. 없으면 그날 23:59까지 */
  applyEndTime: string | null
}

const KST = '+09:00'
const DAY_MS = 24 * 60 * 60 * 1000
const KST_OFFSET_MS = 9 * 60 * 60 * 1000

/** 이 시각부터 마감(포함하지 않음). */
export function contestDeadline(p: ContestPeriod): Date {
  if (p.applyEndTime == null) {
    return new Date(Date.parse(`${p.applyEndDate}T00:00:00${KST}`) + DAY_MS)
  }
  return new Date(`${p.applyEndDate}T${withSeconds(p.applyEndTime)}${KST}`)
}

export function contestStatus(p: ContestPeriod, now: Date): ContestStatus {
  if (now.getTime() >= contestDeadline(p).getTime()) return 'CLOSED'
  if (p.applyStart != null && now.getTime() < parseStart(p.applyStart).getTime()) return 'UPCOMING'
  return 'OPEN'
}

/** 한국 날짜 기준 "마감일 - 오늘". 0이면 오늘 마감. */
export function contestDDay(p: ContestPeriod, now: Date): number {
  const todayKst = Math.floor((now.getTime() + KST_OFFSET_MS) / DAY_MS)
  const endDay = Math.floor(Date.parse(`${p.applyEndDate}T00:00:00Z`) / DAY_MS)
  return endDay - todayKst
}

export function dDayLabel(status: ContestStatus, dDay: number): string {
  if (status === 'CLOSED') return '마감'
  if (status === 'UPCOMING') return '접수 예정'
  return dDay === 0 ? '오늘 마감' : `D-${dDay}`
}

function parseStart(value: string): Date {
  return value.length === 10 ? new Date(`${value}T00:00:00${KST}`) : new Date(value)
}

function withSeconds(time: string): string {
  return time.length === 5 ? `${time}:00` : time
}
