import createClient from 'openapi-fetch'
import type { components, paths } from './schema'

export type Schemas = components['schemas']

/** 서버 오류(RFC 9457 Problem Details). 화면은 detail을 그대로 보여 줘도 된다(서버가 사용자용 문구로 쓴다). */
export class ApiError extends Error {
  readonly status: number
  readonly detail: string | undefined

  constructor(status: number, detail?: string) {
    super(detail ?? `요청에 실패했어요 (${status})`)
    this.name = 'ApiError'
    this.status = status
    this.detail = detail
  }
}

// 웹은 같은 주소(/api, 개발 중엔 Vite 프록시), 앱(Capacitor)은 VITE_API_BASE_URL로 서버 주소를 준다.
const baseUrl = import.meta.env.VITE_API_BASE_URL || globalThis.location?.origin || ''

export const api = createClient<paths>({ baseUrl })

/** openapi-fetch 결과에서 data를 꺼내고, 실패면 ApiError를 던진다(TanStack Query가 error로 받는다). */
export function unwrap<T>(result: { data?: T; error?: unknown; response: Response }): T {
  if (result.data !== undefined) return result.data
  const problem = result.error as { detail?: string } | undefined
  throw new ApiError(result.response.status, problem?.detail)
}
