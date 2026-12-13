import { Link, NavLink, Outlet } from 'react-router'
import { useUsageTracking } from '../shared/analytics/useUsageTracking'
import { APP_NAME } from '../shared/config/app'
import styles from './Layout.module.css'

const TABS = [
  { to: '/', label: '홈', end: true, icon: 'M4 11l8-7 8 7v9h-5v-6H9v6H4z' },
  { to: '/contests', label: '공모전', end: false, icon: 'M6 3h12v18H6zM9 8h6M9 12h6M9 16h4' },
  { to: '/festivals', label: '축제', end: false, icon: 'M12 21s-7-6.2-7-11a7 7 0 0114 0c0 4.8-7 11-7 11zM12 12.5a2.5 2.5 0 100-5 2.5 2.5 0 000 5z' },
  { to: '/me', label: '내 정보', end: false, icon: 'M12 12a4 4 0 100-8 4 4 0 000 8zM4 21c1-4 4-6 8-6s7 2 8 6' },
] as const

export function Layout() {
  useUsageTracking()
  return (
    <div className={styles.shell}>
      <a href="#main" className={styles.skip}>본문으로 건너뛰기</a>
      <header className={styles.header}>
        <div className={styles.headerInner}>
          <Link to="/" className={styles.logo}>{APP_NAME}</Link>
          <nav aria-label="주요 메뉴" className={styles.tabs}>
            {TABS.map((tab) => (
              <NavLink key={tab.to} to={tab.to} end={tab.end} className={styles.tab}>
                <svg aria-hidden="true" width="24" height="24" viewBox="0 0 24 24" className={styles.icon}>
                  <path d={tab.icon} fill="none" stroke="currentColor" strokeWidth="1.8" strokeLinejoin="round" strokeLinecap="round" />
                </svg>
                <span>{tab.label}</span>
              </NavLink>
            ))}
          </nav>
        </div>
      </header>
      <main id="main" className={styles.main}>
        <Outlet />
      </main>
      <footer className={styles.footer}>
        <Link to="/feedback">의견 보내기</Link>
        <Link to="/terms">이용약관</Link>
        <Link to="/privacy">개인정보 처리방침</Link>
      </footer>
    </div>
  )
}
