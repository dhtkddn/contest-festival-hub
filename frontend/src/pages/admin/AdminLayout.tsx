import { useQueryClient } from '@tanstack/react-query'
import { useEffect } from 'react'
import { NavLink, Outlet } from 'react-router'
import { endAdminSession, useAdminEmail } from '../../shared/auth/adminSession'
import { APP_NAME } from '../../shared/config/app'
import { Button } from '../../shared/ui/Button'
import { AdminLogin } from './AdminLogin'
import styles from './admin.module.css'

const MENU = [
  { to: '/admin', label: '현황', end: true },
  { to: '/admin/contests', label: '공모전', end: false },
  { to: '/admin/festivals', label: '축제', end: false },
  { to: '/admin/import', label: 'CSV 등록', end: false },
  { to: '/admin/links', label: '죽은 링크', end: false },
  { to: '/admin/feedback', label: '의견함', end: false },
  { to: '/admin/audit', label: '작업 기록', end: false },
] as const

/** 관리자 화면의 틀. 로그인하지 않았으면 어느 주소로 와도 로그인부터 보여 준다. */
export function AdminLayout() {
  const email = useAdminEmail()
  const queryClient = useQueryClient()

  // 로그아웃·만료 때 앞 관리자가 본 자료가 남지 않게 지운다
  useEffect(() => {
    if (!email) queryClient.removeQueries({ queryKey: ['admin'] })
  }, [email, queryClient])

  if (!email) return <AdminLogin />

  return (
    <div className={styles.shell}>
      <header className={styles.header}>
        <p className={styles.brand}>{APP_NAME} 관리</p>
        <p className={styles.who}>{email}</p>
        <Button variant="text" onClick={endAdminSession}>로그아웃</Button>
      </header>
      <nav aria-label="관리 메뉴" className={styles.menu}>
        {MENU.map((m) => (
          <NavLink key={m.to} to={m.to} end={m.end} className={styles.menuLink}>{m.label}</NavLink>
        ))}
      </nav>
      <main className={styles.main}>
        <Outlet />
      </main>
    </div>
  )
}
