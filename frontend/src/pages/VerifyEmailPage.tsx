import { useMutation } from '@tanstack/react-query'
import { useEffect, useRef } from 'react'
import { Link, useSearchParams } from 'react-router'
import { authApi } from '../entities/member/api'
import { failureText } from '../shared/api/failureText'
import { Skeleton } from '../shared/ui/Skeleton'
import styles from './AuthPages.module.css'

/** 메일의 주소로 들어오는 화면. 토큰은 한 번만 쓸 수 있어서 요청도 한 번만 보낸다. */
export function VerifyEmailPage() {
  const token = useSearchParams()[0].get('token')
  const { mutate, isSuccess, isError, error } = useMutation({ mutationFn: (t: string) => authApi.verifyEmail(t) })
  const sent = useRef(false)

  useEffect(() => {
    if (token && !sent.current) {
      sent.current = true // 개발 모드에서 효과가 두 번 돌아도 한 번만
      mutate(token)
    }
  }, [token, mutate])

  return (
    <div className={styles.page}>
      <div className={styles.card} role="status">
        {isSuccess ? (
          <>
            <h1 className={styles.title}>이메일 확인이 끝났어요</h1>
            <p>이제 로그인해서 찜과 내 달력을 쓸 수 있어요.</p>
            <p className={styles.links}><Link to="/login">로그인하러 가기</Link></p>
          </>
        ) : !token || isError ? (
          <>
            <h1 className={styles.title}>이메일을 확인하지 못했어요</h1>
            <p>{token ? failureText(error) : '주소가 올바르지 않아요. 메일의 주소를 다시 눌러 주세요.'}</p>
            <p className={styles.lead}>로그인 화면에서 이메일과 비밀번호를 넣으면 인증 메일을 다시 받을 수 있어요.</p>
            <p className={styles.links}><Link to="/login">로그인 화면으로</Link></p>
          </>
        ) : (
          <>
            <h1 className={styles.title}>이메일을 확인하는 중이에요</h1>
            <Skeleton height={20} />
          </>
        )}
      </div>
    </div>
  )
}
