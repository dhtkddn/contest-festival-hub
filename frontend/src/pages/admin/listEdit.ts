/** 목록의 i번째 칸을 바꾼 새 목록 */
export function replaceAt<T>(list: readonly T[], index: number, patch: Partial<T>): T[] {
  return list.map((item, i) => (i === index ? { ...item, ...patch } : item))
}

export function removeAt<T>(list: readonly T[], index: number): T[] {
  return list.filter((_, i) => i !== index)
}

/** 대표 링크는 하나만: i번째를 대표로 하면 나머지는 내린다 */
export function setPrimary<T extends { primary: boolean }>(list: readonly T[], index: number, on: boolean): T[] {
  return list.map((item, i) => ({ ...item, primary: i === index ? on : on ? false : item.primary }))
}
