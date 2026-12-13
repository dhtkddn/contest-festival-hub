import { describe, expect, it } from 'vitest'
import table from '../../../../shared/contest-period-cases.json'
import { contestDDay, contestStatus, dDayLabel } from './contestPeriod'

describe('contestPeriod (백엔드 ContestPeriodTest와 같은 표)', () => {
  it.each(table.cases)('$name', (c) => {
    const now = new Date(c.now)
    const period = { applyStart: c.applyStart, applyEndDate: c.applyEndDate, applyEndTime: c.applyEndTime }

    expect(contestStatus(period, now)).toBe(c.status)
    expect(contestDDay(period, now)).toBe(c.dDay)
  })

  it('API 형식의 시작 시각(오프셋 포함)도 읽는다', () => {
    const period = { applyStart: '2026-12-14T10:00:00+09:00', applyEndDate: '2026-12-31', applyEndTime: null }

    expect(contestStatus(period, new Date('2026-12-14T09:59:00+09:00'))).toBe('UPCOMING')
    expect(contestStatus(period, new Date('2026-12-14T10:00:00+09:00'))).toBe('OPEN')
  })
})

describe('dDayLabel', () => {
  it('상태와 D-day를 화면 문구로 바꾼다', () => {
    expect(dDayLabel('OPEN', 0)).toBe('오늘 마감')
    expect(dDayLabel('OPEN', 7)).toBe('D-7')
    expect(dDayLabel('UPCOMING', 18)).toBe('접수 예정')
    expect(dDayLabel('CLOSED', -1)).toBe('마감')
  })
})
