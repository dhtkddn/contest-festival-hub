import { formatDate } from '../contest/labels'
import type { Schemas } from '../../shared/api/client'

type Status = Schemas['FestivalSummary']['status']

/** 카드 왼쪽 표에 쓰는 말. 진행 중이 가장 눈에 띄어야 한다. */
export function festivalBadge(status: Status, daysUntilStart: number | null): string {
  if (status === 'ONGOING') return '진행 중'
  if (status === 'ENDED') return '끝남'
  if (daysUntilStart === 1) return '내일'
  return daysUntilStart != null ? `D-${daysUntilStart}` : '예정'
}

export function festivalTone(status: Status): 'normal' | 'calm' | 'muted' {
  if (status === 'ONGOING') return 'normal'
  return status === 'ENDED' ? 'muted' : 'calm'
}

/** '12.20 (일) ~ 12.25 (금)'. 하루짜리는 한 번만. 종료일을 모르면 '종료일 미정'. */
export function formatFestivalDates(start: string, end: string | null, currentYear: number): string {
  if (end == null) return `${formatDate(start, currentYear)} ~ 종료일 미정`
  return start === end ? formatDate(start, currentYear) : `${formatDate(start, currentYear)} ~ ${formatDate(end, currentYear)}`
}

export function formatRegion(sidoName: string, sigunguName: string | null): string {
  return sigunguName ? `${sidoName} ${sigunguName}` : sidoName
}

export const FESTIVAL_LINK_LABEL: Record<Schemas['FestivalLink']['kind'], string> = {
  OFFICIAL: '공식 페이지',
  GOV_LIST: '정부 축제 목록',
  TOURISM_ORG: '관광공사 안내',
  AGGREGATOR: '모음 글',
}

export const FESTIVAL_SOURCE_LABEL: Record<string, string> = {
  PUBLIC_DATA: '공공데이터포털 전국문화축제표준데이터',
  ADMIN: '운영자 등록',
  SHEET: '운영자 수집',
  SAMPLE: '화면 확인용 견본',
}
