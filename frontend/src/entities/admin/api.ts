import { queryOptions } from '@tanstack/react-query'
import { api, unwrap, type Schemas } from '../../shared/api/client'
import { startAdminSession } from '../../shared/auth/adminSession'

export type ContestInput = Schemas['ContestInput']
export type FestivalInput = Schemas['FestivalInput']
export type FeedbackStatus = Schemas['FeedbackRow']['status']
export type ContentKind = 'contests' | 'festivals'

/** 관리자 자료. 키가 모두 'admin'으로 시작해서 로그아웃할 때 한 번에 지운다. */
export const adminQueries = {
  stats: () =>
    queryOptions({
      queryKey: ['admin', 'stats'],
      queryFn: async ({ signal }) => unwrap(await api.GET('/api/v1/admin/stats', { signal })),
    }),
  list: (kind: ContentKind, q: string, page: number) =>
    queryOptions({
      queryKey: ['admin', kind, 'list', q, page],
      queryFn: async ({ signal }) => {
        const init = { signal, params: { query: { q: q || undefined, page } } }
        return unwrap(kind === 'contests' ? await api.GET('/api/v1/admin/contests', init) : await api.GET('/api/v1/admin/festivals', init))
      },
      placeholderData: (previous) => previous,
    }),
  contest: (id: number) =>
    queryOptions({
      queryKey: ['admin', 'contests', 'one', id],
      queryFn: async ({ signal }) => unwrap(await api.GET('/api/v1/admin/contests/{id}', { signal, params: { path: { id } } })),
      gcTime: 0, // 수정 화면은 늘 서버의 지금 값으로 시작한다
    }),
  festival: (id: number) =>
    queryOptions({
      queryKey: ['admin', 'festivals', 'one', id],
      queryFn: async ({ signal }) => unwrap(await api.GET('/api/v1/admin/festivals/{id}', { signal, params: { path: { id } } })),
      gcTime: 0,
    }),
  deadLinks: () =>
    queryOptions({
      queryKey: ['admin', 'link-checks'],
      queryFn: async ({ signal }) => unwrap(await api.GET('/api/v1/admin/link-checks', { signal })),
    }),
  feedback: (status: FeedbackStatus | null) =>
    queryOptions({
      queryKey: ['admin', 'feedback', status],
      queryFn: async ({ signal }) =>
        unwrap(await api.GET('/api/v1/admin/inbox/feedback', { signal, params: { query: { status: status ?? undefined } } })),
    }),
  audit: () =>
    queryOptions({
      queryKey: ['admin', 'audit'],
      queryFn: async ({ signal }) => unwrap(await api.GET('/api/v1/admin/audit-logs', { signal })),
    }),
}

const csv = { headers: { 'Content-Type': 'text/csv' }, bodySerializer: (body: string) => body }

export const adminApi = {
  login: async (email: string, password: string) =>
    unwrap(await api.POST('/api/v1/admin/auth/login', { body: { email, password } })).challengeToken,
  verifyTotp: async (challengeToken: string, code: string) => {
    startAdminSession(unwrap(await api.POST('/api/v1/admin/auth/totp', { body: { challengeToken, code } })))
  },
  saveContest: async (id: number | null, body: ContestInput) =>
    id == null
      ? unwrap(await api.POST('/api/v1/admin/contests', { body })).id
      : (unwrap(await api.PUT('/api/v1/admin/contests/{id}', { params: { path: { id } }, body })), id),
  saveFestival: async (id: number | null, body: FestivalInput) =>
    id == null
      ? unwrap(await api.POST('/api/v1/admin/festivals', { body })).id
      : (unwrap(await api.PUT('/api/v1/admin/festivals/{id}', { params: { path: { id } }, body })), id),
  setHidden: async (kind: ContentKind, id: number, hidden: boolean) => {
    const init = { params: { path: { id } } }
    if (kind === 'contests') {
      unwrap(hidden ? await api.POST('/api/v1/admin/contests/{id}/hide', init) : await api.DELETE('/api/v1/admin/contests/{id}/hide', init))
    } else {
      unwrap(hidden ? await api.POST('/api/v1/admin/festivals/{id}/hide', init) : await api.DELETE('/api/v1/admin/festivals/{id}/hide', init))
    }
  },
  importContests: async (text: string, dryRun: boolean) =>
    unwrap(await api.POST('/api/v1/admin/imports/contests', { params: { query: { dryRun } }, body: text, ...csv })),
  importFestivals: async (text: string) => unwrap(await api.POST('/api/v1/admin/imports/festivals', { body: text, ...csv })),
  updateFeedback: async (id: number, status: FeedbackStatus, rejectReason: string | null) =>
    unwrap(await api.PATCH('/api/v1/admin/inbox/feedback/{id}', { params: { path: { id } }, body: { status, rejectReason } })),
}
