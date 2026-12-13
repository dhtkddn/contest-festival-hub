import { subscribeSession, sessionStatus } from '../auth/session'
import { isNativeApp } from './platform'
import { attachPushListeners, resumePush } from './push'
import { safeAppPath } from './safeAppPath'

interface Navigator {
  navigate: (path: string) => unknown
}

/**
 * 앱에서만 필요한 동작을 켠다(웹에서는 아무것도 하지 않는다).
 * - 기기의 뒤로 가기: 앞 화면이 있으면 돌아가고, 없으면 앱을 내린다(끝내지 않는다).
 * - 푸시 알림 누름, 앱 링크로 열림: 해당 화면으로 이동.
 * 바깥 사이트 링크(신청하러 가기)는 Capacitor가 기기 브라우저로 연다(앱 주소가 아닌 주소의 기본 동작).
 */
export async function startNativeShell(router: Navigator) {
  if (!isNativeApp()) return
  const { App } = await import('@capacitor/app')

  await App.addListener('backButton', ({ canGoBack }) => {
    if (canGoBack) window.history.back()
    else void App.minimizeApp()
  })

  await App.addListener('appUrlOpen', ({ url }) => {
    try {
      const parsed = new URL(url)
      const path = safeAppPath(parsed.pathname + parsed.search)
      if (path) void router.navigate(path)
    } catch {
      // 읽을 수 없는 주소는 무시한다
    }
  })

  await attachPushListeners((path) => void router.navigate(path))

  // 로그인 상태가 되면(앱을 다시 열어 세션을 되찾았을 때 포함) 기기 토큰을 그 회원 것으로 등록한다
  let wasMember = false
  const sync = () => {
    const member = sessionStatus() === 'member'
    if (member && !wasMember) void resumePush()
    wasMember = member
  }
  subscribeSession(sync)
  sync()
}
