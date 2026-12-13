import { describe, expect, it } from 'vitest'
import { activeFilterCount, EMPTY_FILTERS, parseFilters, toSearchParams } from './filters'

describe('목록 필터 ↔ 주소', () => {
  it('주소에서 읽고 같은 주소로 되돌린다', () => {
    const query = 'level=HIGH&level=MIDDLE&category=3&participation=TEAM&noRegionLimit=true&age=16&q=%EA%B3%BC%ED%95%99&sort=prize'
    const filters = parseFilters(new URLSearchParams(query))

    expect(filters).toEqual({
      ...EMPTY_FILTERS,
      level: ['HIGH', 'MIDDLE'],
      category: [3],
      participation: ['TEAM'],
      noRegionLimit: true,
      age: 16,
      q: '과학',
      sort: 'prize',
    })
    expect(toSearchParams(filters).toString()).toBe(query)
  })

  it('빈 필터는 빈 주소', () => {
    expect(toSearchParams(EMPTY_FILTERS).toString()).toBe('')
  })

  it('모르는 값과 중복은 버린다', () => {
    const filters = parseFilters(new URLSearchParams('level=KINDER&level=HIGH&level=HIGH&category=abc&age=-3&sort=random'))

    expect(filters.level).toEqual(['HIGH'])
    expect(filters.category).toEqual([])
    expect(filters.age).toBeNull()
    expect(filters.sort).toBe('deadline')
  })

  it('필터 개수는 정렬·검색어를 세지 않는다', () => {
    expect(activeFilterCount({ ...EMPTY_FILTERS, level: ['HIGH'], noRegionLimit: true, q: 'x', sort: 'prize' })).toBe(2)
  })

  it('달력 보기와 달을 주소에 담고, 목록 보기에서는 달을 버린다', () => {
    const f = parseFilters(new URLSearchParams('view=calendar&month=2027-01&level=HIGH'))
    expect(f.view).toBe('calendar')
    expect(f.month).toBe('2027-01')
    expect(toSearchParams(f).toString()).toBe('level=HIGH&view=calendar&month=2027-01')
    expect(parseFilters(new URLSearchParams('view=calendar&month=2027-13')).month).toBeNull()
    expect(parseFilters(new URLSearchParams('month=2027-01'))).toMatchObject({ view: 'list', month: null })
    expect(toSearchParams({ ...f, view: 'list' }).toString()).toBe('level=HIGH')
  })
})
