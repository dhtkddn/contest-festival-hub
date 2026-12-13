import { queryOptions } from '@tanstack/react-query'
import { api, unwrap, type Schemas } from '../../shared/api/client'
import { endSession, startSession, whenRefreshSettled } from '../../shared/auth/session'
import { forgetPushToken } from '../../shared/native/push'

export type Me = Schemas['Me']
export type NotificationSettings = Schemas['NotificationSettings']
export type BookmarkType = 'contests' | 'festivals'

/** 서버(AuthService.PASSWORD_MIN/MAX)와 같은 값 */
export const PASSWORD_MIN = 8
export const PASSWORD_MAX = 64

/** 로그인한 사람의 자료. 키가 모두 'me'로 시작해서 로그아웃할 때 한 번에 지운다. */
export const meQueries = {
  profile: () =>
    queryOptions({
      queryKey: ['me', 'profile'],
      queryFn: async ({ signal }) => unwrap(await api.GET('/api/v1/me', { signal })),
    }),
  bookmarkIds: () =>
    queryOptions({
      queryKey: ['me', 'bookmark-ids'],
      queryFn: async ({ signal }) => unwrap(await api.GET('/api/v1/me/bookmarks/ids', { signal })),
    }),
  contestBookmarks: () =>
    queryOptions({
      queryKey: ['me', 'bookmarks', 'contests'],
      queryFn: async ({ signal }) => unwrap(await api.GET('/api/v1/me/bookmarks/contests', { signal })),
    }),
  festivalBookmarks: () =>
    queryOptions({
      queryKey: ['me', 'bookmarks', 'festivals'],
      queryFn: async ({ signal }) => unwrap(await api.GET('/api/v1/me/bookmarks/festivals', { signal })),
    }),
  notificationSettings: () =>
    queryOptions({
      queryKey: ['me', 'notification-settings'],
      queryFn: async ({ signal }) => unwrap(await api.GET('/api/v1/me/notification-settings', { signal })),
    }),
  calendar: (month: string) =>
    queryOptions({
      queryKey: ['me', 'calendar', month],
      queryFn: async ({ signal }) => unwrap(await api.GET('/api/v1/me/calendar', { signal, params: { query: { month } } })),
      placeholderData: (previous) => previous,
    }),
}

export const authApi = {
  signup: async (body: Schemas['SignupRequest']) => unwrap(await api.POST('/api/v1/auth/signup', { body })),
  resendVerification: async (email: string) =>
    unwrap(await api.POST('/api/v1/auth/email-verifications/resend', { body: { email } })),
  verifyEmail: async (token: string) => unwrap(await api.POST('/api/v1/auth/email-verifications', { body: { token } })),
  login: async (email: string, password: string) => {
    startSession(unwrap(await api.POST('/api/v1/auth/login', { body: { email, password } })))
  },
  logout: async () => {
    try {
      await whenRefreshSettled()
      await forgetPushToken() // 앱: 이 기기로 앞 사람의 알림이 가지 않게
      await api.POST('/api/v1/auth/logout')
    } finally {
      endSession() // 서버에 닿지 못해도 이 기기에서는 로그아웃한다
    }
  },
  requestPasswordReset: async (email: string) => unwrap(await api.POST('/api/v1/auth/password-resets', { body: { email } })),
  confirmPasswordReset: async (token: string, newPassword: string) =>
    unwrap(await api.POST('/api/v1/auth/password-resets/confirm', { body: { token, newPassword } })),
}

export const meApi = {
  update: async (body: Schemas['ProfileRequest']) => unwrap(await api.PUT('/api/v1/me', { body })),
  withdraw: async (password: string) => {
    unwrap(await api.DELETE('/api/v1/me', { body: { password } }))
    endSession()
  },
  saveNotificationSettings: async (body: NotificationSettings) =>
    unwrap(await api.PUT('/api/v1/me/notification-settings', { body })),
  setBookmark: async (type: BookmarkType, id: number, on: boolean) => {
    const init = { params: { path: { type, id } } }
    unwrap(on ? await api.PUT('/api/v1/me/bookmarks/{type}/{id}', init) : await api.DELETE('/api/v1/me/bookmarks/{type}/{id}', init))
  },
}

/** 로그인 없이 쓰는 것: 메일의 수신 거부 링크, 의견 보내기. */
export const publicApi = {
  unsubscribe: async (token: string) => unwrap(await api.POST('/api/v1/notifications/unsubscribe', { body: { token } })),
  sendFeedback: async (body: Schemas['FeedbackRequest']) => unwrap(await api.POST('/api/v1/feedback', { body })),
}

export const FEEDBACK_MAX = 500
