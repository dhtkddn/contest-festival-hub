import { describe, expect, it } from 'vitest'
import { tierScale } from './tiers'

describe('tierScale', () => {
  it('수가 적을 때는 고정 경계(1, 2~3, 4~6, 7 이상)', () => {
    const s = tierScale(5)
    expect([0, 1, 2, 3, 4, 6, 7].map(s.tierOf)).toEqual([0, 1, 2, 2, 3, 3, 4])
    expect(s.legend).toEqual(['없음', '1개', '2~3개', '4~6개', '7개 이상'])
  })

  it('수가 많아지면 가장 많은 지역을 기준으로 네 단계로 나눈다', () => {
    const s = tierScale(40)
    expect([0, 1, 10, 11, 20, 21, 30, 31, 40].map(s.tierOf)).toEqual([0, 1, 1, 2, 2, 3, 3, 4, 4])
    expect(s.legend).toEqual(['없음', '1~10개', '11~20개', '21~30개', '31개 이상'])
  })

  it('나누어떨어지지 않아도 단계가 겹치거나 비지 않는다', () => {
    const s = tierScale(9)
    expect([1, 3, 4, 5, 6, 7, 8, 9].map(s.tierOf)).toEqual([1, 1, 2, 2, 3, 3, 4, 4])
    expect(s.legend).toEqual(['없음', '1~3개', '4~5개', '6~7개', '8개 이상'])
  })

  it('축제가 하나도 없어도 깨지지 않는다', () => {
    expect(tierScale(0).tierOf(0)).toBe(0)
  })
})
