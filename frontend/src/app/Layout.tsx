import { NavLink, Outlet } from 'react-router'
import { APP_NAME } from '../shared/config/app'

const TABS = [
  { to: '/', label: '홈', end: true },
  { to: '/contests', label: '공모전', end: false },
  { to: '/festivals', label: '축제', end: false },
  { to: '/me', label: '내 정보', end: false },
] as const

export function Layout() {
  return (
    <>
      <header>
        <span>{APP_NAME}</span>
      </header>
      <main>
        <Outlet />
      </main>
      <nav aria-label="주요 메뉴">
        {TABS.map((tab) => (
          <NavLink key={tab.to} to={tab.to} end={tab.end}>
            {tab.label}
          </NavLink>
        ))}
      </nav>
    </>
  )
}
