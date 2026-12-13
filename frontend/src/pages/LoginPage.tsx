import { useMutation } from '@tanstack/react-query'
import { type FormEvent, useState } from 'react'
import { Link, Navigate, useLocation, useNavigate } from 'react-router'
import { authApi } from '../entities/member/api'
import { ApiError } from '../shared/api/client'
import { failureText } from '../shared/api/failureText'
import { useSession } from '../shared/auth/session'
import { Button } from '../shared/ui/Button'
import { TextField } from '../shared/ui/TextField'
import styles from './AuthPages.module.css'

/** 로그인 뒤 돌아갈 곳. 바깥 주소로 보내는 데 쓰이지 않게 이 사이트 안의 경로만 받는다. */
function returnPath(state: unknown): string {
  const from = (state as { from?: unknown } | null)?.from
  return typeof from === 'string' && from.startsWith('/') && !from.startsWith('//') ? from : '/me'
}

export function LoginPage() {
  const status = useSession()
  const navigate = useNavigate()
  const to = returnPath(useLocation().state)
  const [email, setEmail] = useState('')
  const [password, setPassword] = useState('')
  const login = useMutation({
    mutationFn: () => authApi.login(email.trim(), password),
    onSuccess: () => navigate(to, { replace: true }),
  })
  const resend = useMutation({ mutationFn: () => authApi.resendVerification(email.trim()) })
  const notVerified = login.error instanceof ApiError && login.error.code === 'EMAIL_NOT_VERIFIED'

  if (status === 'member' && !login.isSuccess) return <Navigate to={to} replace />

  const submit = (e: FormEvent) => {
    e.preventDefault()
    resend.reset()
    login.mutate()
  }

  return (
    <div className={styles.page}>
      <div className={styles.card}>
        <h1 className={styles.title}>로그인</h1>
        <form className={styles.form} onSubmit={submit} noValidate>
          <TextField label="이메일" type="email" autoComplete="email" inputMode="email" required
            value={email} onChange={(e) => setEmail(e.target.value)} />
          <TextField label="비밀번호" type="password" autoComplete="current-password" required
            value={password} onChange={(e) => setPassword(e.target.value)} />
          {login.isError && (
            <div className={styles.error} role="alert">
              <p>{failureText(login.error)}</p>
              {notVerified && !resend.isSuccess && (
                <Button variant="text" onClick={() => resend.mutate()} disabled={resend.isPending}>인증 메일 다시 받기</Button>
              )}
              {resend.isSuccess && <p>인증 메일을 다시 보냈어요. 메일함을 확인해 주세요.</p>}
              {resend.isError && <p>{failureText(resend.error)}</p>}
            </div>
          )}
          <Button type="submit" variant="primary" block disabled={login.isPending || !email || !password}>
            {login.isPending ? '로그인하는 중' : '로그인하기'}
          </Button>
        </form>
        <p className={styles.links}>
          <Link to="/signup">가입하기</Link>
          <Link to="/password-reset">비밀번호를 잊었어요</Link>
        </p>
      </div>
    </div>
  )
}
