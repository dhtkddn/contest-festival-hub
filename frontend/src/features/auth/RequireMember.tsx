import type { ReactNode } from 'react'
import { Link, useLocation } from 'react-router'
import { useSession } from '../../shared/auth/session'
import { Skeleton } from '../../shared/ui/Skeleton'
import { StateMessage } from '../../shared/ui/StateMessage'
import { GuardianNote } from './GuardianNote'
import styles from './auth.module.css'

/** 로그인한 뒤 돌아올 곳을 싣는 로그인 링크. */
export function LoginLink({ children = '로그인하기', primary = true }: { children?: ReactNode; primary?: boolean }) {
  const { pathname, search } = useLocation()
  return (
    <Link to="/login" state={{ from: pathname + search }} className={`${styles.link} ${primary ? styles.linkPrimary : ''}`}>
      {children}
    </Link>
  )
}

/** 로그인이 필요한 화면의 문지기. 비회원에게는 왜 필요한지와 다음에 할 일을 보여 준다. */
export function RequireMember({ what, children }: { what: string; children: ReactNode }) {
  const status = useSession()
  if (status === 'loading') {
    return <div className={styles.gate} aria-busy="true"><Skeleton height={120} /></div>
  }
  if (status === 'guest') {
    return (
      <div className={styles.gate}>
        <StateMessage
          title={`${what} 로그인이 필요해요`}
          action={
            <span className={styles.gateActions}>
              <LoginLink />
              <Link to="/signup" className={styles.link}>가입하기</Link>
            </span>
          }
        >
          찾아보기와 상세 보기는 로그인 없이도 전부 쓸 수 있어요.
        </StateMessage>
        <GuardianNote />
      </div>
    )
  }
  return <>{children}</>
}
