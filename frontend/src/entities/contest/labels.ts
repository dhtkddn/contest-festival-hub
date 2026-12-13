import type { HostType, ParticipationType, ProgressMode, SchoolLevel } from './filters'

export const SCHOOL_LEVEL_LABEL: Record<SchoolLevel, string> = {
  ELEMENTARY: '초등학생',
  MIDDLE: '중학생',
  HIGH: '고등학생',
  UNIVERSITY: '대학생',
  GENERAL: '일반인',
}

export const PARTICIPATION_LABEL: Record<ParticipationType, string> = {
  INDIVIDUAL: '개인',
  TEAM: '팀',
  ORGANIZATION: '단체',
}

export const PROGRESS_MODE_LABEL: Record<ProgressMode, string> = {
  ONLINE: '온라인',
  OFFLINE: '오프라인',
  HYBRID: '온·오프라인',
  SUBMISSION: '작품 제출',
}

export const HOST_TYPE_LABEL: Record<HostType, string> = {
  GOV: '정부',
  PUBLIC: '공공기관',
  COMPANY: '기업',
  UNIVERSITY: '대학',
  NONPROFIT: '민간 단체',
}

/** CT-10: 모르는 값 자리에 쓰는 문구. */
export const UNKNOWN = '주최 측 공지를 확인하세요'

const WEEKDAYS = ['일', '월', '화', '수', '목', '금', '토']

/** '2026-12-16' → '12.16 (수)'. 해가 다르면 '2027.1.2 (토)'. */
export function formatDate(isoDate: string, currentYear?: number): string {
  const [y, m, d] = isoDate.split('-').map(Number)
  const weekday = WEEKDAYS[new Date(Date.UTC(y, m - 1, d)).getUTCDay()]
  const md = `${m}.${d}`
  return currentYear != null && y !== currentYear ? `${y}.${md} (${weekday})` : `${md} (${weekday})`
}

/** '18:00:00' → '18:00' */
export function formatTime(time: string): string {
  return time.slice(0, 5)
}

/** 원 단위 → '300만 원', '1억 2,000만 원', '5,000원' */
export function formatPrize(krw: number): string {
  if (krw < 10_000) return `${krw.toLocaleString('ko-KR')}원`
  const eok = Math.floor(krw / 100_000_000)
  const man = Math.floor((krw % 100_000_000) / 10_000)
  const parts = []
  if (eok > 0) parts.push(`${eok.toLocaleString('ko-KR')}억`)
  if (man > 0) parts.push(`${man.toLocaleString('ko-KR')}만`)
  return `${parts.join(' ')} 원`
}

/** 나이 범위 문구. 둘 다 모르면 null. */
export function formatAge(min: number | null, max: number | null): string | null {
  if (min != null && max != null) return `만 ${min}~${max}세`
  if (min != null) return `만 ${min}세 이상`
  if (max != null) return `만 ${max}세 이하`
  return null
}

/** 대상 목록 문구. 초·중·고처럼 줄여 쓰지 않고 그대로 적는다(어르신·어린 학생도 읽음). */
export function formatTargets(levels: SchoolLevel[]): string | null {
  return levels.length ? levels.map((l) => SCHOOL_LEVEL_LABEL[l]).join(', ') : null
}
