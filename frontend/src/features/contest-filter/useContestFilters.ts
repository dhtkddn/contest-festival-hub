import { useCallback, useMemo } from 'react'
import { useSearchParams } from 'react-router'
import { type ContestFilters, parseFilters, toSearchParams } from '../../entities/contest/filters'

/** 필터 상태의 유일한 자리는 주소(CT-05). 바꿀 때마다 기록을 쌓지 않고 바꿔 끼운다(뒤로 가기가 화면 단위로 움직이도록). */
export function useContestFilters() {
  const [params, setParams] = useSearchParams()
  const filters = useMemo(() => parseFilters(params), [params])
  const update = useCallback(
    (patch: Partial<ContestFilters>) => {
      setParams(toSearchParams({ ...parseFilters(params), ...patch }), { replace: true })
    },
    [params, setParams],
  )
  return { filters, update }
}

export function toggle<T>(values: T[], value: T): T[] {
  return values.includes(value) ? values.filter((v) => v !== value) : [...values, value]
}
