import { describe, expect, it } from 'vitest'
import { isCategoryActive, toggleChild, toggleParent } from './categorySelection'

const art = { id: 1, children: [{ id: 11 }, { id: 12 }] }

describe('분야 고르기', () => {
  it('대분류를 켜면 대분류 id 하나만 담는다(서버가 소분류까지 찾는다)', () => {
    expect(toggleParent([5], art)).toEqual([5, 1])
  })

  it('소분류를 고르면 대분류 전체 대신 그 소분류만 남는다', () => {
    expect(toggleChild([5, 1], art, 11)).toEqual([5, 11])
    expect(toggleChild([5, 11], art, 12)).toEqual([5, 11, 12])
    expect(isCategoryActive([11], art)).toBe(true)
  })

  it('마지막 소분류를 끄면 대분류 전체로 돌아간다', () => {
    expect(toggleChild([11], art, 11)).toEqual([1])
  })

  it('대분류를 끄면 그 소분류도 함께 빠진다', () => {
    expect(toggleParent([5, 11, 12], art)).toEqual([5])
  })
})
