import type { RouteObject } from 'react-router'
import { ContestDetailPage } from '../pages/ContestDetailPage'
import { ContestsPage } from '../pages/ContestsPage'
import { FestivalsPage } from '../pages/FestivalsPage'
import { HomePage } from '../pages/HomePage'
import { MePage } from '../pages/MePage'
import { NotFoundPage } from '../pages/NotFoundPage'
import { Layout } from './Layout'

export const routes: RouteObject[] = [
  {
    path: '/',
    Component: Layout,
    children: [
      { index: true, Component: HomePage },
      { path: 'contests', Component: ContestsPage },
      { path: 'contests/:id', Component: ContestDetailPage },
      { path: 'festivals', Component: FestivalsPage },
      { path: 'me', Component: MePage },
      { path: '*', Component: NotFoundPage },
    ],
  },
]
