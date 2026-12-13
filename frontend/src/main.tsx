import { StrictMode } from 'react'
import { createRoot } from 'react-dom/client'
import { createBrowserRouter } from 'react-router'
import { AppProviders } from './app/App'
import { routes } from './app/router'
import { startNativeShell } from './shared/native/appShell'
import './shared/styles/global.css'

const router = createBrowserRouter(routes)
void startNativeShell(router) // 앱에서만 동작(뒤로 가기, 푸시)

createRoot(document.getElementById('root')!).render(
  <StrictMode>
    <AppProviders router={router} />
  </StrictMode>,
)
