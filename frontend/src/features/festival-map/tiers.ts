/** 축제 수 → 색 단계(0은 회색, 1~4는 주 색상 진하기). 경계값은 데이터가 늘면 다시 정한다. */
export function tierOf(count: number): 0 | 1 | 2 | 3 | 4 {
  if (count <= 0) return 0
  if (count === 1) return 1
  if (count <= 3) return 2
  if (count <= 6) return 3
  return 4
}

export const TIER_LEGEND = ['없음', '1개', '2~3개', '4~6개', '7개 이상'] as const

/** 기준일(YYYY-MM-DD) 이후에도 열리는 축제만 센다. 종료일을 모르면 센다(지난 축제인지 알 수 없으므로). */
export function countBySido<T extends { sido: string | null; end: string | null }>(items: T[], today: string): Map<string, T[]> {
  const out = new Map<string, T[]>()
  for (const f of items) {
    if (!f.sido || (f.end != null && f.end < today)) continue
    out.set(f.sido, [...(out.get(f.sido) ?? []), f])
  }
  return out
}
