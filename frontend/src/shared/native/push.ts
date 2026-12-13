import { api, unwrap } from '../api/client'
import { sessionStatus } from '../auth/session'
import { isNativeApp } from './platform'
import { safeAppPath } from './safeAppPath'

/**
 * 앱 푸시(브리프 10절, ADR-0023).
 * - 알림 권한은 처음 찜할 때 묻는다(앱을 열자마자 묻지 않는다).
 * - 받은 기기 토큰은 로그인한 회원의 것으로 서버에 등록한다. 로그아웃하면 지운다.
 * - 알림을 누르면 알림에 실린 경로(이 앱 안의 경로만)로 간다.
 * 웹 브라우저에서는 아무 일도 하지 않는다.
 * Firebase 설정 파일(google-services.json) 없이 만든 앱에서 등록을 부르면 앱이 꺼진다(JS에서 잡을 수 없다).
 * 그래서 빌드할 때 VITE_PUSH_ENABLED=true를 준 앱에서만 권한을 묻고 등록한다.
 */
function pushAvailable() {
  return isNativeApp() && import.meta.env.VITE_PUSH_ENABLED === 'true'
}

const DEFAULT_PATH = '/me/calendar'
let listening = false
/** 이 기기의 토큰(메모리에만). 로그아웃할 때 서버에서 지우려고 기억한다 */
let currentToken: string | null = null

async function plugin() {
  return (await import('@capacitor/push-notifications')).PushNotifications
}

async function saveToken(token: string) {
  currentToken = token
  if (sessionStatus() !== 'member') return // 로그인한 뒤 resumePush가 다시 등록한다
  try {
    unwrap(await api.POST('/api/v1/me/device-tokens', { body: { token, platform: 'ANDROID' } }))
  } catch {
    // 등록에 실패해도 화면을 막지 않는다. 다음에 앱을 열 때 다시 시도한다
  }
}

/** 앱을 열 때 한 번: 토큰 수신과 알림 누름을 듣는다. */
export async function attachPushListeners(navigate: (path: string) => void) {
  if (!isNativeApp() || listening) return
  listening = true
  const push = await plugin()
  await push.addListener('registration', (token) => void saveToken(token.value))
  await push.addListener('registrationError', () => undefined)
  await push.addListener('pushNotificationActionPerformed', (action) => {
    navigate(safeAppPath((action.notification.data as { path?: unknown } | undefined)?.path) ?? DEFAULT_PATH)
  })
}

/**
 * 찜에 성공한 직후에 부른다. 아직 한 번도 묻지 않았으면 그때 권한을 묻는다.
 * 한 번 거절하면 Android는 'prompt-with-rationale'로 알려 준다. 그때는 다시 묻지 않는다(기기 설정에서 켤 수 있다).
 */
export async function askPushAfterBookmark() {
  if (!pushAvailable()) return
  const push = await plugin()
  let permission = (await push.checkPermissions()).receive
  if (permission === 'prompt') {
    permission = (await push.requestPermissions()).receive
  }
  if (permission === 'granted') await push.register()
}

/** 로그인했거나 앱을 다시 열었을 때: 이미 허용한 기기면 토큰을 다시 받아 등록한다(토큰은 바뀔 수 있다). 묻지는 않는다. */
export async function resumePush() {
  if (!pushAvailable()) return
  const push = await plugin()
  if ((await push.checkPermissions()).receive === 'granted') await push.register()
}

/** 로그아웃 직전에 부른다(아직 토큰이 유효할 때). 이 기기로 앞 사람의 알림이 가지 않게 서버에서 지운다. */
export async function forgetPushToken() {
  if (!isNativeApp() || !currentToken) return
  try {
    await api.DELETE('/api/v1/me/device-tokens', { body: { token: currentToken } })
  } catch {
    // 지우지 못해도 로그아웃은 계속한다. 다음 사람이 로그인하면 서버가 토큰의 주인을 바꾼다
  }
}

/** 테스트 전용 */
export function resetPushForTest() {
  listening = false
  currentToken = null
}
