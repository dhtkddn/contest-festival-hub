import { describe, expect, it } from 'vitest'
import { addDays, parseFestivalFilters, periodRange, toFestivalParams } from './period'

describe('periodRange', () => {
  it('전체는 오늘부터 끝없이', () => {
    expect(periodRange({ period: 'all', from: null, to: null }, '2026-12-13')).toEqual({ from: '2026-12-13', to: null })
  })

  it('이번 주말은 다가오는 토·일. 토요일이면 오늘부터, 일요일이면 오늘 하루', () => {
    const weekend = (today: string) => periodRange({ period: 'weekend', from: null, to: null }, today)
    expect(weekend('2026-12-14')).toEqual({ from: '2026-12-19', to: '2026-12-20' }) // 월
    expect(weekend('2026-12-18')).toEqual({ from: '2026-12-19', to: '2026-12-20' }) // 금
    expect(weekend('2026-12-19')).toEqual({ from: '2026-12-19', to: '2026-12-20' }) // 토
    expect(weekend('2026-12-13')).toEqual({ from: '2026-12-13', to: '2026-12-13' }) // 일
  })

  it('이번 달은 오늘부터 말일까지, 다음 달은 1일부터 말일까지(해 넘김, 윤년 포함)', () => {
    expect(periodRange({ period: 'this-month', from: null, to: null }, '2026-12-13')).toEqual({ from: '2026-12-13', to: '2026-12-31' })
    expect(periodRange({ period: 'next-month', from: null, to: null }, '2026-12-13')).toEqual({ from: '2027-01-01', to: '2027-01-31' })
    expect(periodRange({ period: 'next-month', from: null, to: null }, '2028-01-31')).toEqual({ from: '2028-02-01', to: '2028-02-29' })
  })

  it('직접 선택은 준 날짜 그대로. 시작이 없으면 오늘부터', () => {
    expect(periodRange({ period: 'custom', from: '2027-03-01', to: '2027-03-05' }, '2026-12-13')).toEqual({ from: '2027-03-01', to: '2027-03-05' })
    expect(periodRange({ period: 'custom', from: null, to: '2027-03-05' }, '2026-12-13')).toEqual({ from: '2026-12-13', to: '2027-03-05' })
    // 끝 날짜만 있고 그 날이 이미 지났으면 시작이 끝보다 늦어지지 않게 그 날 하루로 본다
    expect(periodRange({ period: 'custom', from: null, to: '2026-12-01' }, '2026-12-13')).toEqual({ from: '2026-12-01', to: '2026-12-01' })
  })
})

describe('addDays', () => {
  it('달과 해를 넘긴다', () => {
    expect(addDays('2026-12-31', 1)).toBe('2027-01-01')
    expect(addDays('2027-03-01', -1)).toBe('2027-02-28')
  })
})

describe('주소(URL)와 조건', () => {
  it('주소를 읽고 다시 쓰면 같다', () => {
    const f = parseFestivalFilters(new URLSearchParams('sido=11&sigungu=11680&period=weekend'))
    expect(f).toEqual({ sido: '11', sigungu: '11680', period: 'weekend', from: null, to: null })
    expect(toFestivalParams(f).toString()).toBe('period=weekend&sido=11&sigungu=11680')
  })

  it('from·to가 있으면 직접 선택', () => {
    const f = parseFestivalFilters(new URLSearchParams('from=2027-01-01&to=2027-01-03'))
    expect(f.period).toBe('custom')
    expect(toFestivalParams(f).toString()).toBe('from=2027-01-01&to=2027-01-03')
  })

  it('이상한 값은 버린다: 모르는 기간, 날짜가 아닌 값, 거꾸로 된 기간, 시도 없는 시군구', () => {
    expect(parseFestivalFilters(new URLSearchParams('period=someday&sigungu=11680'))).toEqual({ sido: null, sigungu: null, period: 'all', from: null, to: null })
    expect(parseFestivalFilters(new URLSearchParams('from=tomorrow')).period).toBe('all')
    expect(parseFestivalFilters(new URLSearchParams('from=2027-02-30')).period).toBe('all')
    expect(parseFestivalFilters(new URLSearchParams('from=2027-01-05&to=2027-01-01'))).toMatchObject({ period: 'custom', from: '2027-01-05', to: null })
    expect(parseFestivalFilters(new URLSearchParams('sido=<script>')).sido).toBeNull()
  })

  it('기본값은 주소에 쓰지 않는다', () => {
    expect(toFestivalParams({ sido: null, sigungu: null, period: 'all', from: null, to: null }).toString()).toBe('')
  })
})
