import { addDays } from '../../entities/festival/period'

export interface Spanning {
  startDate: string
  endDate: string | null
}

/** 일정이 그 달 안에서 걸치는 날짜들. 종료일을 모르면 시작일 하루로 본다. */
export function daysInMonth(item: Spanning, month: string): string[] {
  const first = `${month}-01`
  const last = addDays(addDays(first, 31).slice(0, 8) + '01', -1)
  const end = item.endDate && item.endDate > item.startDate ? item.endDate : item.startDate
  const days: string[] = []
  for (let d = item.startDate < first ? first : item.startDate; d <= end && d <= last; d = addDays(d, 1)) days.push(d)
  return days
}
