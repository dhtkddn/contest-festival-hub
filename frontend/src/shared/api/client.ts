import createClient from 'openapi-fetch'
import { adminToken, endAdminSession } from '../auth/adminSession'
import { endSession, freshAccessToken } from '../auth/session'
import type { components, paths } from './schema'

export type Schemas = components['schemas']

/** 서버 오류(RFC 9457 Problem Details). 화면은 detail을 그대로 보여 줘도 된다(서버가 사용자용 문구로 쓴다). */
export class ApiError extends Error {
  readonly status: number
  readonly detail: string | undefined
  /** 서버가 준 기계용 코드(EMAIL_NOT_VERIFIED 등) */
  readonly code: string | undefined

  constructor(status: number, detail?: string, code?: string) {
    super(detail ?? `요청에 실패했어요 (${status})`)
    this.name = 'ApiError'
    this.status = status
    this.detail = detail
    this.code = code
  }
}

// 웹은 같은 주소(/api, 개발 중엔 Vite 프록시), 앱(Capacitor)은 VITE_API_BASE_URL로 서버 주소를 준다.
const baseUrl = import.meta.env.VITE_API_BASE_URL || globalThis.location?.origin || ''

// fetch를 호출 시점에 찾게 해 테스트에서 바꿔 끼울 수 있게 한다
export const api = createClient<paths>({ baseUrl, fetch: (request) => globalThis.fetch(request) })

function needsLogin(schemaPath: string): boolean {
  return schemaPath.startsWith('/api/v1/me')
}

function needsAdmin(schemaPath: string): boolean {
  return schemaPath.startsWith('/api/v1/admin/') && !schemaPath.startsWith('/api/v1/admin/auth/')
}

// 내 정보·찜처럼 로그인이 필요한 주소에만 토큰을 붙인다. 공개 조회는 토큰 없이 보내 캐시가 갈리지 않게 한다.
api.use({
  async onRequest({ request, schemaPath }) {
    if (needsAdmin(schemaPath)) {
      const admin = adminToken()
      if (admin) request.headers.set('Authorization', `Bearer ${admin}`)
      return request
    }
    if (!needsLogin(schemaPath)) return undefined
    const token = await freshAccessToken()
    if (token) request.headers.set('Authorization', `Bearer ${token}`)
    return request
  },
  onResponse({ response, schemaPath }) {
    // 토큰이 있는데도 401이면 세션이 끝난 것이다(탈퇴, 다른 기기에서 비밀번호 변경)
    if (response.status === 401 && needsLogin(schemaPath)) endSession()
    if (response.status === 401 && needsAdmin(schemaPath)) endAdminSession()
    return undefined
  },
})

/** openapi-fetch 결과에서 data를 꺼내고, 실패면 ApiError를 던진다(TanStack Query가 error로 받는다). */
export function unwrap<T>(result: { data?: T; error?: unknown; response: Response }): T {
  if (result.data !== undefined) return result.data
  if (result.response.ok) return undefined as T // 본문 없는 성공(202, 204)
  const problem = result.error as { detail?: string; code?: string } | undefined
  throw new ApiError(result.response.status, problem?.detail, problem?.code)
}
