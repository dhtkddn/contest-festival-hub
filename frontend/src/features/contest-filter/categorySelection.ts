/** 분야 고르기 규칙(CT-03). 서버는 대분류 id를 주면 그 아래 소분류까지 찾는다. */
interface Parent { id: number; children: { id: number }[] }

const childIds = (p: Parent) => p.children.map((c) => c.id)

/** 대분류 자신이나 그 소분류 중 하나라도 골랐는가. */
export function isCategoryActive(selected: number[], parent: Parent): boolean {
  return selected.includes(parent.id) || childIds(parent).some((id) => selected.includes(id))
}

/** 이 대분류와 그 소분류를 모두 뺀 나머지. */
export function withoutFamily(selected: number[], parent: Parent): number[] {
  const family = new Set([parent.id, ...childIds(parent)])
  return selected.filter((id) => !family.has(id))
}

/** 대분류 칩: 켜져 있으면(소분류만 고른 상태 포함) 통째로 끄고, 꺼져 있으면 대분류 전체를 켠다. */
export function toggleParent(selected: number[], parent: Parent): number[] {
  const rest = withoutFamily(selected, parent)
  return isCategoryActive(selected, parent) ? rest : [...rest, parent.id]
}

/**
 * 소분류 칩: 대분류 "전체" 대신 고른 소분류만 남긴다.
 * 마지막 소분류를 끄면 다시 대분류 전체로 돌아간다(칩이 사라져 버리지 않게).
 */
export function toggleChild(selected: number[], parent: Parent, childId: number): number[] {
  const rest = withoutFamily(selected, parent)
  const chosen = childIds(parent).filter((id) => selected.includes(id))
  const next = chosen.includes(childId) ? chosen.filter((id) => id !== childId) : [...chosen, childId]
  return next.length === 0 ? [...rest, parent.id] : [...rest, ...next]
}
