import { ApiError } from './client'

/** 서버가 준 문구가 있으면 그대로, 없으면(연결 끊김, 서버 오류) 다시 시도를 권한다. */
export function failureText(error: unknown): string {
  if (error instanceof ApiError && error.status < 500 && error.detail) return error.detail
  return '지금은 처리하지 못했어요. 잠시 후 다시 시도해 주세요.'
}
