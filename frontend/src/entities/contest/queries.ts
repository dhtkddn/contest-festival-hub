import { infiniteQueryOptions, queryOptions } from '@tanstack/react-query'
import { api, unwrap } from '../../shared/api/client'
import type { ContestFilters } from './filters'

const PAGE_SIZE = 20

export const contestQueries = {
  list: (f: ContestFilters) =>
    infiniteQueryOptions({
      queryKey: ['contests', 'list', f],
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
