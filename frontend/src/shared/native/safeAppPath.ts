/** 알림으로 열 수 있는 화면: 홈, 공모전, 축제, 내 정보 아래. 소문자·숫자·`-`·`/`만. */
const ALLOWED = /^\/(?:(?:contests|festivals|me)(?:\/[a-z0-9\-/]*)?)?$/

/**
 * 푸시 알림이 가리키는 "이 앱 안의 경로"만 받는다.
 * 알림 내용은 바깥(FCM)에서 오므로 막을 것을 고르지 않고 열 수 있는 화면만 정해 둔다.
 * (화면 주소는 대소문자를 가리지 않아서 `/admin`만 막으면 `/Admin`이 지나간다.)
 */
export function safeAppPath(value: unknown): string | null {
  if (typeof value !== 'string' || value.length > 200 || value.includes('\\')) return null
  const [path = '', ...query] = value.split('?')
  if (!ALLOWED.test(path) || path.includes('//')) return null
  return query.length > 0 ? `${path}?${query.join('?')}` : path
}
