import { useMutation } from '@tanstack/react-query'
import { type FormEvent, useState } from 'react'
import { adminApi } from '../../entities/admin/api'
import { failureText } from '../../shared/api/failureText'
import { Button } from '../../shared/ui/Button'
import { TextField } from '../../shared/ui/TextField'
import styles from './admin.module.css'

/** 두 단계 로그인: 비밀번호가 맞으면 인증 앱의 6자리 숫자를 묻는다. */
export function AdminLogin() {
  const [email, setEmail] = useState('')
  const [password, setPassword] = useState('')
  const [code, setCode] = useState('')
  const [challenge, setChallenge] = useState<string | null>(null)

  const login = useMutation({
    mutationFn: () => adminApi.login(email.trim(), password),
    onSuccess: (token) => {
      setChallenge(token)
      setPassword('') // 비밀번호는 다음 단계에 필요 없으니 화면에서 지운다
    },
  })
  const verify = useMutation({ mutationFn: () => adminApi.verifyTotp(challenge!, code) })

  const submitPassword = (e: FormEvent) => {
    e.preventDefault()
    login.mutate()
  }
  const submitCode = (e: FormEvent) => {
    e.preventDefault()
    verify.mutate()
  }
  const startOver = () => {
    setChallenge(null)
    setCode('')
    login.reset()
    verify.reset()
  }

  return (
    <div className={styles.loginPage}>
      <div className={styles.card}>
        <h1 className={styles.title}>관리자 로그인</h1>
        {challenge == null ? (
          <form className={styles.form} onSubmit={submitPassword} noValidate>
            <TextField label="이메일" type="email" autoComplete="username" inputMode="email" required
              value={email} onChange={(e) => setEmail(e.target.value)} />
            <TextField label="비밀번호" type="password" autoComplete="current-password" required
              value={password} onChange={(e) => setPassword(e.target.value)} />
            {login.isError && <p className={styles.error} role="alert">{failureText(login.error)}</p>}
            <Button type="submit" variant="primary" block disabled={login.isPending || !email || !password}>
              {login.isPending ? '확인하는 중' : '다음'}
            </Button>
          </form>
        ) : (
          <form className={styles.form} onSubmit={submitCode} noValidate>
            <TextField label="인증 앱의 6자리 숫자" inputMode="numeric" autoComplete="one-time-code" maxLength={6} required
              autoFocus hint="5분 안에 넣어 주세요." value={code}
              onChange={(e) => setCode(e.target.value.replace(/\D/g, ''))} />
            {verify.isError && <p className={styles.error} role="alert">{failureText(verify.error)}</p>}
            <Button type="submit" variant="primary" block disabled={verify.isPending || code.length !== 6}>
              {verify.isPending ? '확인하는 중' : '로그인하기'}
            </Button>
            <Button variant="text" onClick={startOver}>처음부터 다시 하기</Button>
          </form>
        )}
      </div>
    </div>
  )
}
