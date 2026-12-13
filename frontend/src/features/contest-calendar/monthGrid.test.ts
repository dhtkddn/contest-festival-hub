import { describe, expect, it } from 'vitest'
import { monthGrid, shiftMonth } from './monthGrid'

describe('monthGrid', () => {
  it('2026년 12월은 화요일에 시작해 31일까지, 7칸씩 채운다', () => {
    const cells = monthGrid('2026-12')
    expect(cells.slice(0, 3)).toEqual([null, null, '2026-12-01'])
    expect(cells.filter(Boolean)).toHaveLength(31)
    expect(cells.length % 7).toBe(0)
    expect(cells.at(-3)).toBe('2026-12-31')
  })

  it('윤년 2월은 29일', () => {
    expect(monthGrid('2028-02').filter(Boolean)).toHaveLength(29)
  })
})

describe('shiftMonth', () => {
  it('해를 넘긴다', () => {
    expect(shiftMonth('2026-12', 1)).toBe('2027-01')
    expect(shiftMonth('2027-01', -1)).toBe('2026-12')
  })
})
