import { QueryClient } from '@tanstack/react-query'

export function createQueryClient() {
  return new QueryClient({
    defaultOptions: {
      queries: {
        staleTime: 60_000, // 공고는 분 단위로 바뀌지 않는다
        retry: 1,
      },
    },
  })
}
