import type { RouteObject } from 'react-router'
import { ContestDetailPage } from '../pages/ContestDetailPage'
import { ContestsPage } from '../pages/ContestsPage'
import { FestivalDetailPage } from '../pages/FestivalDetailPage'
import { FestivalListPage } from '../pages/FestivalListPage'
import { FestivalsNearbyPage } from '../pages/FestivalsNearbyPage'
import { FestivalsPage } from '../pages/FestivalsPage'
import { HomePage } from '../pages/HomePage'
import { MePage } from '../pages/MePage'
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
      { path: '*', Component: NotFoundPage },
    ],
  },
]
