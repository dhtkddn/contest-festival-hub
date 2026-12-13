import { describe, expect, it } from 'vitest'
import { countBySido, tierOf } from './tiers'

describe('지도 색 단계', () => {
  it('0은 회색, 많을수록 진하게', () => {
    expect([0, 1, 2, 3, 4, 6, 7, 30].map(tierOf)).toEqual([0, 1, 2, 2, 3, 3, 4, 4])
  })

  it('기준일 전에 끝난 축제는 세지 않고, 종료일을 모르면 센다', () => {
    const m = countBySido([
      { sido: '11', end: '2026-12-12' },
      { sido: '11', end: '2026-12-13' },
      { sido: '11', end: null },
      { sido: null, end: null },
    ], '2026-12-13')

    expect(m.get('11')).toHaveLength(2)
    expect(m.size).toBe(1)
  })
})
