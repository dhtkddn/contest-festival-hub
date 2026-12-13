import { describe, expect, it } from 'vitest'
import { removeAt, replaceAt, setPrimary } from './listEdit'

describe('링크·일정 목록 고치기', () => {
  const links = [
    { url: 'a', primary: true },
    { url: 'b', primary: false },
  ]

  it('한 칸만 바꾸고 나머지와 원래 목록은 그대로 둔다', () => {
    expect(replaceAt(links, 1, { url: 'c' })).toEqual([{ url: 'a', primary: true }, { url: 'c', primary: false }])
    expect(links[1].url).toBe('b')
  })

  it('한 칸을 지운다', () => {
    expect(removeAt(links, 0)).toEqual([{ url: 'b', primary: false }])
  })

  it('대표 링크는 하나만 남는다', () => {
    expect(setPrimary(links, 1, true).map((l) => l.primary)).toEqual([false, true])
  })

  it('대표를 내리면 다른 링크의 표시는 건드리지 않는다', () => {
    expect(setPrimary(links, 0, false).map((l) => l.primary)).toEqual([false, false])
    expect(setPrimary(links, 1, false).map((l) => l.primary)).toEqual([true, false])
  })
})
