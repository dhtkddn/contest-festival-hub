/**
 * 푸시 알림이나 앱 링크가 가리키는 "이 앱 안의 경로"만 받는다.
 * 알림 내용은 바깥(FCM)에서 오므로, 다른 사이트 주소나 이상한 값이면 버린다.
 */
export function safeAppPath(value: unknown): string | null {
  if (typeof value !== 'string' || value.length > 200) return null
  if (!value.startsWith('/') || value.startsWith('//') || value.includes('\\')) return null
  if (value.startsWith('/admin')) return null // 알림으로 관리자 화면을 열 일은 없다
  return value
}
