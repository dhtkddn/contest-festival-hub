import type { RouteObject } from 'react-router'
import { ContestDetailPage } from '../pages/ContestDetailPage'
import { ContestsPage } from '../pages/ContestsPage'
import { FestivalDetailPage } from '../pages/FestivalDetailPage'
import { FestivalListPage } from '../pages/FestivalListPage'
import { FestivalsNearbyPage } from '../pages/FestivalsNearbyPage'
import { FestivalsPage } from '../pages/FestivalsPage'
import { HomePage } from '../pages/HomePage'
import { PrivacyPage, TermsPage } from '../pages/LegalPage'
import { LoginPage } from '../pages/LoginPage'
import { MePage } from '../pages/MePage'
import { MyBookmarksPage } from '../pages/MyBookmarksPage'
import { MyCalendarPage } from '../pages/MyCalendarPage'
import { PasswordResetConfirmPage, PasswordResetPage } from '../pages/PasswordResetPage'
import { SignupPage } from '../pages/SignupPage'
import { UnsubscribePage } from '../pages/UnsubscribePage'
import { VerifyEmailPage } from '../pages/VerifyEmailPage'
import { FeedbackPage } from '../pages/FeedbackPage'
import { PastContestsPage } from '../pages/PastContestsPage'
import { NotFoundPage } from '../pages/NotFoundPage'
import { Layout } from './Layout'

export const routes: RouteObject[] = [
  {
    path: '/',
    Component: Layout,
    children: [
      { index: true, Component: HomePage },
      { path: 'contests', Component: ContestsPage },
      { path: 'contests/past', Component: PastContestsPage },
      { path: 'contests/:id', Component: ContestDetailPage },
      { path: 'festivals', Component: FestivalsPage },
      { path: 'festivals/list', Component: FestivalListPage },
      { path: 'festivals/nearby', Component: FestivalsNearbyPage },
      { path: 'festivals/:id', Component: FestivalDetailPage },
      { path: 'me', Component: MePage },
      { path: 'me/bookmarks', Component: MyBookmarksPage },
      { path: 'me/calendar', Component: MyCalendarPage },
      { path: 'login', Component: LoginPage },
      { path: 'signup', Component: SignupPage },
      { path: 'verify-email', Component: VerifyEmailPage },
      { path: 'password-reset', Component: PasswordResetPage },
      { path: 'password-reset/confirm', Component: PasswordResetConfirmPage },
      { path: 'unsubscribe', Component: UnsubscribePage },
      { path: 'feedback', Component: FeedbackPage },
      { path: 'terms', Component: TermsPage },
      { path: 'privacy', Component: PrivacyPage },
      { path: '*', Component: NotFoundPage },
    ],
  },
]
