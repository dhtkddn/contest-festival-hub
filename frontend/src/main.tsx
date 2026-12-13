import { StrictMode } from 'react'
import { createRoot } from 'react-dom/client'
import { createBrowserRouter } from 'react-router'
import { AppProviders } from './app/App'
import { prefetchForPath } from './app/prefetch'
import { createQueryClient } from './app/queryClient'
import { routes } from './app/router'
import { startNativeShell } from './shared/native/appShell'
import './shared/styles/global.css'

const client = createQueryClient()
prefetchForPath(client, window.location.pathname, window.location.search) // 화면보다 먼저 목록을 부른다
const router = createBrowserRouter(routes)
void startNativeShell(router) // 앱에서만 동작(뒤로 가기, 푸시)

createRoot(document.getElementById('root')!).render(
  <StrictMode>
    <AppProviders router={router} client={client} />
  </StrictMode>,
)
