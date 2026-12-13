import type React from 'react'
import type { RouteObject } from 'react-router'
import { HomePage } from '../pages/HomePage'
import { Layout } from './Layout'

type AdminPages = typeof import('../pages/admin')

/** 관리자 화면은 그 주소에 갈 때만 내려받는다. */
function admin(name: keyof AdminPages) {
  return async () => ({ Component: (await import('../pages/admin'))[name] })
}

/**
 * 첫 화면(홈)만 처음 묶음에 넣고 나머지 화면은 그 주소에 갈 때 내려받는다(8단계, 첫 화면 JS 줄이기).
 * 지도 경로처럼 큰 자료가 홈에 딸려 오지 않는다.
 */
function page<M extends Record<string, unknown>>(load: () => Promise<M>, name: keyof M & string) {
  return async () => ({ Component: (await load())[name] as React.ComponentType })
}

export const routes: RouteObject[] = [
  {
    path: '/admin',
    lazy: admin('AdminLayout'),
    children: [
      { index: true, lazy: admin('AdminDashboardPage') },
      { path: 'contests', lazy: admin('AdminContestsPage') },
      { path: 'contests/new', lazy: admin('AdminContestFormPage') },
      { path: 'contests/:id', lazy: admin('AdminContestFormPage') },
      { path: 'festivals', lazy: admin('AdminFestivalsPage') },
      { path: 'festivals/new', lazy: admin('AdminFestivalFormPage') },
      { path: 'festivals/:id', lazy: admin('AdminFestivalFormPage') },
      { path: 'import', lazy: admin('AdminImportPage') },
      { path: 'links', lazy: admin('AdminLinksPage') },
      { path: 'feedback', lazy: admin('AdminFeedbackPage') },
      { path: 'audit', lazy: admin('AdminAuditPage') },
    ],
  },
  {
    path: '/',
    Component: Layout,
    children: [
      { index: true, Component: HomePage },
      { path: 'contests', lazy: page(() => import('../pages/ContestsPage'), 'ContestsPage') },
      { path: 'contests/past', lazy: page(() => import('../pages/PastContestsPage'), 'PastContestsPage') },
      { path: 'contests/:id', lazy: page(() => import('../pages/ContestDetailPage'), 'ContestDetailPage') },
      { path: 'festivals', lazy: page(() => import('../pages/FestivalsPage'), 'FestivalsPage') },
      { path: 'festivals/list', lazy: page(() => import('../pages/FestivalListPage'), 'FestivalListPage') },
      { path: 'festivals/nearby', lazy: page(() => import('../pages/FestivalsNearbyPage'), 'FestivalsNearbyPage') },
      { path: 'festivals/:id', lazy: page(() => import('../pages/FestivalDetailPage'), 'FestivalDetailPage') },
      { path: 'me', lazy: page(() => import('../pages/MePage'), 'MePage') },
      { path: 'me/bookmarks', lazy: page(() => import('../pages/MyBookmarksPage'), 'MyBookmarksPage') },
      { path: 'me/calendar', lazy: page(() => import('../pages/MyCalendarPage'), 'MyCalendarPage') },
      { path: 'login', lazy: page(() => import('../pages/LoginPage'), 'LoginPage') },
      { path: 'signup', lazy: page(() => import('../pages/SignupPage'), 'SignupPage') },
      { path: 'verify-email', lazy: page(() => import('../pages/VerifyEmailPage'), 'VerifyEmailPage') },
      { path: 'password-reset', lazy: page(() => import('../pages/PasswordResetPage'), 'PasswordResetPage') },
      { path: 'password-reset/confirm', lazy: page(() => import('../pages/PasswordResetPage'), 'PasswordResetConfirmPage') },
      { path: 'unsubscribe', lazy: page(() => import('../pages/UnsubscribePage'), 'UnsubscribePage') },
      { path: 'feedback', lazy: page(() => import('../pages/FeedbackPage'), 'FeedbackPage') },
      { path: 'terms', lazy: page(() => import('../pages/LegalPage'), 'TermsPage') },
      { path: 'privacy', lazy: page(() => import('../pages/LegalPage'), 'PrivacyPage') },
      { path: '*', lazy: page(() => import('../pages/NotFoundPage'), 'NotFoundPage') },
    ],
  },
]
