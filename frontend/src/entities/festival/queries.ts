import { infiniteQueryOptions, queryOptions } from '@tanstack/react-query'
import { api, unwrap } from '../../shared/api/client'

const PAGE_SIZE = 20

export interface FestivalRange {
  from: string
  to: string | null
}

export const festivalQueries = {
  /** 지도 숫자. sido가 없으면 시도별, 있으면 그 시도의 시군구별. */
  regionCounts: (range: FestivalRange, sido: string | null) =>
    queryOptions({
      queryKey: ['festivals', 'region-counts', range, sido],
      queryFn: async ({ signal }) =>
        unwrap(
          await api.GET('/api/v1/festivals/region-counts', {
            signal,
            params: { query: { from: range.from, to: range.to ?? undefined, sido: sido ?? undefined } },
          }),
        ),
      staleTime: 5 * 60_000,
      // 기간을 바꿀 때 지도가 비었다가 다시 채워지지 않게 앞의 숫자를 잠깐 둔다(색이 부드럽게 바뀐다)
      placeholderData: (previous) => previous,
    }),

  list: (range: FestivalRange, sido: string | null, sigungu: string | null) =>
    infiniteQueryOptions({
      queryKey: ['festivals', 'list', range, sido, sigungu],
      initialPageParam: undefined as string | undefined,
      queryFn: async ({ pageParam, signal }) =>
        unwrap(
          await api.GET('/api/v1/festivals', {
            signal,
            params: {
              query: {
                from: range.from,
                to: range.to ?? undefined,
                sido: sido ?? undefined,
                sigungu: sigungu ?? undefined,
                cursor: pageParam,
                size: PAGE_SIZE,
              },
            },
          }),
        ),
      getNextPageParam: (last) => last.nextCursor ?? undefined,
    }),

  detail: (id: number) =>
    queryOptions({
      queryKey: ['festivals', 'detail', id],
      queryFn: async ({ signal }) =>
        unwrap(await api.GET('/api/v1/festivals/{id}', { signal, params: { path: { id } } })),
    }),

  /** 좌표는 요청에만 쓴다. 다시 묻지 않도록 캐시 키에는 소수 셋째 자리(약 100m)까지만 둔다. */
  nearby: (lat: number, lng: number, radiusKm: number) =>
    queryOptions({
      queryKey: ['festivals', 'nearby', lat.toFixed(3), lng.toFixed(3), radiusKm],
      queryFn: async ({ signal }) =>
        unwrap(await api.GET('/api/v1/festivals/nearby', { signal, params: { query: { lat, lng, radiusKm } } })),
      gcTime: 0,
    }),

  regions: () =>
    queryOptions({
      queryKey: ['regions'],
      queryFn: async ({ signal }) => unwrap(await api.GET('/api/v1/regions', { signal })),
      staleTime: 60 * 60_000,
    }),
}
