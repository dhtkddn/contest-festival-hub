import { QueryClientProvider } from '@tanstack/react-query'
import { useEffect, useState } from 'react'
import { RouterProvider } from 'react-router/dom'
import type { createBrowserRouter } from 'react-router'
import { refreshSession, sessionStatus, useSession } from '../shared/auth/session'
import { createQueryClient } from './queryClient'

type AppRouter = ReturnType<typeof createBrowserRouter>

export function AppProviders({ router }: { router: AppRouter }) {
  const [queryClient] = useState(createQueryClient)
  const status = useSession()

  // 앱을 열 때 한 번, 쿠키의 리프레시 토큰으로 로그인 상태를 되찾는다
  useEffect(() => {
    if (sessionStatus() === 'loading') void refreshSession()
  }, [])

  // 로그아웃·탈퇴·세션 만료 때 앞 사람의 자료가 화면에 남지 않게 지운다
  useEffect(() => {
    if (status === 'guest') queryClient.removeQueries({ queryKey: ['me'] })
  }, [status, queryClient])
  return (
    <QueryClientProvider client={queryClient}>
      <RouterProvider router={router} />
    </QueryClientProvider>
  )
}
