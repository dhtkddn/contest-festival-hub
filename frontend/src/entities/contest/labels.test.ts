import { describe, expect, it } from 'vitest'
import { formatAge, formatDate, formatPrize, formatTargets } from './labels'

describe('표시 문구', () => {
  it('날짜는 요일을 붙이고, 해가 다를 때만 연도를 쓴다', () => {
    expect(formatDate('2026-12-16', 2026)).toBe('12.16 (수)')
    expect(formatDate('2027-01-02', 2026)).toBe('2027.1.2 (토)')
  })

  it('상금은 만·억 단위로', () => {
    expect(formatPrize(3_000_000)).toBe('300만 원')
    expect(formatPrize(120_000_000)).toBe('1억 2,000만 원')
    expect(formatPrize(100_000_000)).toBe('1억 원')
    expect(formatPrize(5_000)).toBe('5,000원')
  })

  it('나이는 아는 쪽만', () => {
    expect(formatAge(13, 19)).toBe('만 13~19세')
    expect(formatAge(null, 18)).toBe('만 18세 이하')
    expect(formatAge(null, null)).toBeNull()
  })

  it('대상은 그대로 나열', () => {
    expect(formatTargets(['MIDDLE', 'HIGH'])).toBe('중학생, 고등학생')
    expect(formatTargets([])).toBeNull()
  })
})
