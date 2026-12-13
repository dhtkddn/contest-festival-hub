import { QueryClientProvider } from '@tanstack/react-query'
import { useState } from 'react'
import { RouterProvider } from 'react-router/dom'
import type { createBrowserRouter } from 'react-router'
import { createQueryClient } from './queryClient'

type AppRouter = ReturnType<typeof createBrowserRouter>

export function AppProviders({ router }: { router: AppRouter }) {
  const [queryClient] = useState(createQueryClient)
  return (
    <QueryClientProvider client={queryClient}>
      <RouterProvider router={router} />
    </QueryClientProvider>
  )
}
