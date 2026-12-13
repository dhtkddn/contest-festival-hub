import { useMutation } from '@tanstack/react-query'
import { type FormEvent, useState } from 'react'
import { Link, useSearchParams } from 'react-router'
import { authApi, PASSWORD_MAX, PASSWORD_MIN } from '../entities/member/api'
import { failureText } from '../shared/api/failureText'
import { Button } from '../shared/ui/Button'
import { TextField } from '../shared/ui/TextField'
import styles from './AuthPages.module.css'

/** 재설정 메일 받기. 가입 여부는 알려 주지 않는다(서버도 같은 응답을 준다). */
export function PasswordResetPage() {
  const [email, setEmail] = useState('')
  const request = useMutation({ mutationFn: () => authApi.requestPasswordReset(email.trim()) })
  const submit = (e: FormEvent) => {
    e.preventDefault()
    request.mutate()
  }

  return (
    <div className={styles.page}>
      <div className={styles.card}>
        <h1 className={styles.title}>비밀번호 다시 정하기</h1>
        {request.isSuccess ? (
          <div role="status">
            <p>가입된 주소라면 <strong>{email.trim()}</strong>로 메일을 보냈어요. 메일 안의 주소는 30분 동안 쓸 수 있어요.</p>
            <p className={styles.lead}>메일이 오지 않으면 주소를 다시 확인하거나 스팸함을 살펴봐 주세요.</p>
          </div>
        ) : (
          <form className={styles.form} onSubmit={submit} noValidate>
            <p className={styles.lead}>가입한 이메일 주소로 새 비밀번호를 정할 수 있는 주소를 보내 드려요.</p>
            <TextField label="이메일" type="email" autoComplete="email" inputMode="email" required
              value={email} onChange={(e) => setEmail(e.target.value)} />
            {request.isError && <p className={styles.error} role="alert">{failureText(request.error)}</p>}
            <Button type="submit" variant="primary" block disabled={request.isPending || !email}>
              {request.isPending ? '보내는 중' : '재설정 메일 받기'}
            </Button>
          </form>
        )}
        <p className={styles.links}><Link to="/login">로그인 화면으로</Link></p>
      </div>
    </div>
  )
}

/** 메일의 주소로 들어와 새 비밀번호를 정하는 화면. */
export function PasswordResetConfirmPage() {
  const token = useSearchParams()[0].get('token')
  const [password, setPassword] = useState('')
  const [touched, setTouched] = useState(false)
  const confirm = useMutation({ mutationFn: () => authApi.confirmPasswordReset(token ?? '', password) })
  const tooShort = password.length < PASSWORD_MIN
  const submit = (e: FormEvent) => {
    e.preventDefault()
    setTouched(true)
    if (!tooShort) confirm.mutate()
  }

  return (
    <div className={styles.page}>
      <div className={styles.card}>
        <h1 className={styles.title}>새 비밀번호 정하기</h1>
        {confirm.isSuccess ? (
          <div role="status">
            <p>비밀번호를 바꿨어요. 안전을 위해 모든 기기에서 로그아웃했어요.</p>
            <p className={styles.links}><Link to="/login">새 비밀번호로 로그인하기</Link></p>
          </div>
        ) : !token ? (
          <>
            <p>주소가 올바르지 않아요. 메일의 주소를 다시 눌러 주세요.</p>
            <p className={styles.links}><Link to="/password-reset">재설정 메일 다시 받기</Link></p>
          </>
        ) : (
          <form className={styles.form} onSubmit={submit} noValidate>
            <TextField label="새 비밀번호" type="password" autoComplete="new-password" required minLength={PASSWORD_MIN} maxLength={PASSWORD_MAX}
              hint={`${PASSWORD_MIN}자 이상`} error={touched && tooShort ? `비밀번호는 ${PASSWORD_MIN}자 이상으로 정해 주세요.` : null}
              value={password} onChange={(e) => setPassword(e.target.value)} />
            {confirm.isError && (
              <div className={styles.error} role="alert">
                <p>{failureText(confirm.error)}</p>
                <Link to="/password-reset" className={styles.inline}>재설정 메일 다시 받기</Link>
              </div>
            )}
            <Button type="submit" variant="primary" block disabled={confirm.isPending || !password}>
              {confirm.isPending ? '바꾸는 중' : '비밀번호 바꾸기'}
            </Button>
          </form>
        )}
      </div>
    </div>
  )
}
