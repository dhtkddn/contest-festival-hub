import { useMutation } from '@tanstack/react-query'
import { type FormEvent, type ReactNode, useState } from 'react'
import { Link } from 'react-router'
import { authApi, PASSWORD_MAX, PASSWORD_MIN } from '../entities/member/api'
import { GuardianNote } from '../features/auth/GuardianNote'
import { failureText } from '../shared/api/failureText'
import { Button } from '../shared/ui/Button'
import { TextField } from '../shared/ui/TextField'
import styles from './AuthPages.module.css'
import { PrivacyBody } from './legal/PrivacyBody'
import { TermsBody } from './legal/TermsBody'
import { LegalEmbedded } from './legal/embedded'

/** 약관 본문을 가입 화면 안에서 바로 읽게 하는 상자. 본문이 길어 상자 안에서만 스크롤한다. */
function LegalBox({ title, to, checked, onChange, children }: {
  title: string
  to: string
  checked: boolean
  onChange: (checked: boolean) => void
  children: ReactNode
}) {
  return (
    <div className={styles.legal}>
      <div className={styles.legalHead}>
        <h2 className={styles.legalTitle}>{title}</h2>
        <Link to={to} target="_blank" aria-label={`${title} 크게 보기`}>크게 보기</Link>
      </div>
      <div className={styles.legalBody} role="region" aria-label={`${title} 본문`} tabIndex={0}>
        <LegalEmbedded value>{children}</LegalEmbedded>
      </div>
      <label className={styles.check}>
        <input type="checkbox" checked={checked} onChange={(e) => onChange(e.target.checked)} />
        <span>{title}에 동의해요.</span>
      </label>
    </div>
  )
}

export function SignupPage() {
  const [email, setEmail] = useState('')
  const [password, setPassword] = useState('')
  const [over14, setOver14] = useState(false)
  const [passwordAgain, setPasswordAgain] = useState('')
  const [agreedTerms, setAgreedTerms] = useState(false)
  const [agreedPrivacy, setAgreedPrivacy] = useState(false)
  const [touchedAgain, setTouchedAgain] = useState(false)
  const [submitted, setSubmitted] = useState(false)
  const agreed = agreedTerms && agreedPrivacy
  const [touched, setTouched] = useState(false)
  const signup = useMutation({
    mutationFn: () => authApi.signup({ email: email.trim(), password, over14, agreedToTerms: agreed }),
  })
  const resend = useMutation({ mutationFn: () => authApi.resendVerification(email.trim()) })
  const passwordError = touched && password.length < PASSWORD_MIN ? `비밀번호는 ${PASSWORD_MIN}자 이상으로 정해 주세요.` : null

  const mismatch = password !== passwordAgain
  const againError = (submitted || (touchedAgain && passwordAgain !== '')) && mismatch ? '두 비밀번호가 서로 달라요. 다시 확인해 주세요.' : null

  if (signup.isSuccess) {
    return (
      <div className={styles.page}>
        <div className={styles.card} role="status">
          <h1 className={styles.title}>메일함을 확인해 주세요</h1>
          <p>
            <strong>{email.trim()}</strong>로 확인 메일을 보냈어요. 메일 안의 주소를 누르면 가입이 끝나요.
            주소는 24시간 동안 쓸 수 있어요.
          </p>
          <p className={styles.lead}>메일이 안 보이면 스팸함을 확인하거나 다시 받아 보세요.</p>
          {resend.isSuccess ? <p>다시 보냈어요.</p> : (
            <Button onClick={() => resend.mutate()} disabled={resend.isPending}>인증 메일 다시 받기</Button>
          )}
          {resend.isError && <p className={styles.error} role="alert">{failureText(resend.error)}</p>}
          <p className={styles.links}><Link to="/login">로그인하러 가기</Link></p>
        </div>
      </div>
    )
  }

  const submit = (e: FormEvent) => {
    e.preventDefault()
    setTouched(true)
    setSubmitted(true)
    if (password.length < PASSWORD_MIN || mismatch) return
    signup.mutate()
  }

  return (
    <div className={styles.page}>
      <div className={styles.card}>
        <h1 className={styles.title}>가입하기</h1>
        <p className={styles.lead}>가입하면 공모전과 축제를 찜하고 내 달력에서 일정을 볼 수 있어요.</p>
        <form className={styles.form} onSubmit={submit} noValidate>
          <TextField label="이메일" type="email" autoComplete="email" inputMode="email" required
            hint="이 주소로 확인 메일을 보내요."
            value={email} onChange={(e) => setEmail(e.target.value)} />
          <TextField label="비밀번호" type="password" autoComplete="new-password" required minLength={PASSWORD_MIN} maxLength={PASSWORD_MAX}
            hint={`${PASSWORD_MIN}자 이상. 다른 곳에서 쓰지 않는 비밀번호를 권해요.`} error={passwordError}
            value={password} onChange={(e) => setPassword(e.target.value)} onBlur={() => setTouched(true)} />
          <TextField label="비밀번호 확인" type="password" autoComplete="new-password" required maxLength={PASSWORD_MAX}
            hint="같은 비밀번호를 한 번 더 적어 주세요." error={againError}
            value={passwordAgain} onChange={(e) => setPasswordAgain(e.target.value)} onBlur={() => setTouchedAgain(true)} />
          <div>
            <label className={styles.check}>
              <input type="checkbox" checked={over14} onChange={(e) => setOver14(e.target.checked)} />
              <span>만 14세 이상이에요.</span>
            </label>
            <GuardianNote />
          </div>
          <LegalBox title="이용약관" to="/terms" checked={agreedTerms} onChange={setAgreedTerms}><TermsBody /></LegalBox>
          <LegalBox title="개인정보 처리방침" to="/privacy" checked={agreedPrivacy} onChange={setAgreedPrivacy}><PrivacyBody /></LegalBox>
          {signup.isError && <p className={styles.error} role="alert">{failureText(signup.error)}</p>}
          <Button type="submit" variant="primary" block disabled={signup.isPending || !email || !password || !passwordAgain || !over14 || !agreed}>
            {signup.isPending ? '가입하는 중' : '가입하고 확인 메일 받기'}
          </Button>
        </form>
        <p className={styles.links}><Link to="/login">이미 가입했어요</Link></p>
      </div>
    </div>
  )
}
