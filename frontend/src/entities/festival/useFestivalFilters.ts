import { useCallback, useMemo, useState } from 'react'
import { useSearchParams } from 'react-router'
import { type FestivalFilters, parseFestivalFilters, periodRange, todayInSeoul, toFestivalParams } from './period'

/**
 * 축제 조건을 주소(URL)에서 읽고 쓴다. 지도와 목록이 같은 주소 규칙을 쓰므로 서로 오갈 때 조건이 이어진다(FE-05).
 * 지역을 고르는 것은 새 기록으로 쌓아 "뒤로 가기"로 전국 화면에 돌아오게 하고(브리프 9.4), 기간 바꾸기는 기록을 바꿔 쓴다.
 */
export function useFestivalFilters() {
  const [params, setParams] = useSearchParams()
  const [today] = useState(() => todayInSeoul())
  const key = params.toString()
  const filters = useMemo(() => parseFestivalFilters(new URLSearchParams(key)), [key])
  const range = useMemo(() => periodRange(filters, today), [filters, today])

  const update = useCallback(
    (patch: Partial<FestivalFilters>) => {
      const next = { ...filters, ...patch }
      if (patch.sido !== undefined && patch.sigungu === undefined) next.sigungu = null
      const regionChanged = next.sido !== filters.sido || next.sigungu !== filters.sigungu
      setParams(toFestivalParams(next), { replace: !regionChanged })
    },
    [filters, setParams],
  )

  return { filters, range, today, update, search: key }
}
