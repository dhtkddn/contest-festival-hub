import { describe, expect, it } from 'vitest'
import { daysInMonth } from './calendarDays'

describe('daysInMonth', () => {
  it('하루짜리와 종료일 모름은 시작일 하루', () => {
    expect(daysInMonth({ startDate: '2026-12-31', endDate: null }, '2026-12')).toEqual(['2026-12-31'])
    expect(daysInMonth({ startDate: '2026-12-10', endDate: '2026-12-10' }, '2026-12')).toEqual(['2026-12-10'])
  })

  it('달을 넘는 일정은 그 달에 걸친 날만', () => {
    const item = { startDate: '2026-12-30', endDate: '2027-01-02' }
    expect(daysInMonth(item, '2026-12')).toEqual(['2026-12-30', '2026-12-31'])
    expect(daysInMonth(item, '2027-01')).toEqual(['2027-01-01', '2027-01-02'])
    expect(daysInMonth(item, '2027-02')).toEqual([])
  })

  it('2월 끝을 넘지 않는다', () => {
    expect(daysInMonth({ startDate: '2027-02-27', endDate: '2027-03-05' }, '2027-02')).toEqual(['2027-02-27', '2027-02-28'])
    expect(daysInMonth({ startDate: '2028-02-28', endDate: '2028-03-01' }, '2028-02')).toEqual(['2028-02-28', '2028-02-29'])
  })
})
