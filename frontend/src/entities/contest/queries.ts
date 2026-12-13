import { infiniteQueryOptions, queryOptions } from '@tanstack/react-query'
import { api, unwrap } from '../../shared/api/client'
import type { ContestFilters } from './filters'

const PAGE_SIZE = 20

export const contestQueries = {
  list: (f: ContestFilters) =>
    infiniteQueryOptions({
      // 보기 방식과 달은 목록 결과와 무관하므로 키에서 뺀다
      queryKey: ['contests', 'list', { ...f, view: undefined, month: undefined }],
      initialPageParam: undefined as string | undefined,
      queryFn: async ({ pageParam, signal }) =>
        unwrap(
          await api.GET('/api/v1/contests', {
            signal,
            params: {
              query: {
                level: f.level.length ? f.level : undefined,
                category: f.category.length ? f.category : undefined,
                participation: f.participation.length ? f.participation : undefined,
                mode: f.mode.length ? f.mode : undefined,
                hostType: f.hostType.length ? f.hostType : undefined,
                noRegionLimit: f.noRegionLimit || undefined,
                age: f.age ?? undefined,
                q: f.q || undefined,
                sort: f.sort,
                cursor: pageParam,
                size: PAGE_SIZE,
              },
            },
          }),
        ),
      getNextPageParam: (last) => last.nextCursor ?? undefined,
    }),

  /** 공고 달력(CT-13): 그 달에 마감하는 공모전 전부. 필터는 목록과 같다. */
  calendar: (f: ContestFilters, month: string) =>
    queryOptions({
      queryKey: ['contests', 'calendar', month, f.level, f.category, f.participation, f.mode, f.hostType, f.noRegionLimit, f.age, f.q],
      queryFn: async ({ signal }) =>
        unwrap(
          await api.GET('/api/v1/contests/calendar', {
            signal,
            params: {
              query: {
                month,
                level: f.level.length ? f.level : undefined,
                category: f.category.length ? f.category : undefined,
                participation: f.participation.length ? f.participation : undefined,
                mode: f.mode.length ? f.mode : undefined,
                hostType: f.hostType.length ? f.hostType : undefined,
                noRegionLimit: f.noRegionLimit || undefined,
                age: f.age ?? undefined,
                q: f.q || undefined,
              },
            },
          }),
        ),
      placeholderData: (previous) => previous,
    }),

  /** 지난 공모전(CT-09): 최근에 마감된 것부터. */
  past: (q: string) =>
    infiniteQueryOptions({
      queryKey: ['contests', 'past', q],
      initialPageParam: undefined as string | undefined,
      queryFn: async ({ pageParam, signal }) =>
        unwrap(
          await api.GET('/api/v1/contests/past', {
            signal,
            params: { query: { q: q || undefined, cursor: pageParam, size: PAGE_SIZE } },
          }),
        ),
      getNextPageParam: (last) => last.nextCursor ?? undefined,
    }),

  detail: (id: number) =>
    queryOptions({
      queryKey: ['contests', 'detail', id],
      queryFn: async ({ signal }) =>
        unwrap(await api.GET('/api/v1/contests/{id}', { signal, params: { path: { id } } })),
    }),

  categories: () =>
    queryOptions({
      queryKey: ['categories'],
      queryFn: async ({ signal }) => unwrap(await api.GET('/api/v1/categories', { signal })),
      staleTime: 60 * 60_000, // 분야는 거의 바뀌지 않는다
    }),
}
