import { QueryClient } from '@tanstack/react-query'
import { ApiError } from '../shared/api/client'

export function createQueryClient() {
  return new QueryClient({
    defaultOptions: {
      queries: {
        staleTime: 60_000, // 공고는 분 단위로 바뀌지 않는다
        // 400·404처럼 다시 해도 같은 답이 오는 오류는 다시 시도하지 않는다
        retry: (count, error) => !(error instanceof ApiError && error.status < 500) && count < 1,
      },
    },
  })
}
