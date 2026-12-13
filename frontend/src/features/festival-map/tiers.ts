export type Tier = 0 | 1 | 2 | 3 | 4

export interface TierScale {
  tierOf: (count: number) => Tier
  /** 색 단계 설명 5개(0단계부터). 색만으로 구분하지 않도록 범위를 글로 적는다 */
  legend: string[]
}

const FIXED_BOUNDS = [1, 3, 6]

/**
 * 축제 수 → 색 단계(0은 회색, 1~4는 주 색상 진하기).
 * 가장 많은 지역이 7개 이하면 고정 경계를 쓰고, 그보다 많으면 가장 많은 지역을 넷으로 나눈다.
 * 기간을 바꾸거나 데이터가 늘어도 지도가 한 색으로 몰리지 않게 하려는 것이다(ADR-0019).
 *
 * @param max 지금 보이는 지역 중 가장 큰 수
 */
export function tierScale(max: number): TierScale {
  // bounds[i]는 (i+1)단계의 마지막 수
  const bounds = max <= 7 ? FIXED_BOUNDS : [1, 2, 3].map((i) => Math.ceil((max * i) / 4))
  const tierOf = (count: number): Tier => {
    if (count <= 0) return 0
    return (1 + bounds.filter((b) => count > b).length) as Tier
  }
  const range = (from: number, to: number) => (from === to ? `${from}개` : `${from}~${to}개`)
  return {
    tierOf,
    legend: ['없음', range(1, bounds[0]), range(bounds[0] + 1, bounds[1]), range(bounds[1] + 1, bounds[2]), `${bounds[2] + 1}개 이상`],
  }
}
