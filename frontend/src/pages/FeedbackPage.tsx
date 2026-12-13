import { useMutation } from '@tanstack/react-query'
import { type FormEvent, useState } from 'react'
import { Link } from 'react-router'
import { FEEDBACK_MAX, publicApi } from '../entities/member/api'
import { failureText } from '../shared/api/failureText'
import type { Schemas } from '../shared/api/client'
import { Button } from '../shared/ui/Button'
import { ToggleChip } from '../shared/ui/Chip'
import auth from './AuthPages.module.css'
import styles from './FeedbackPage.module.css'

type Found = NonNullable<Schemas['FeedbackRequest']['found']>

const ANSWERS: { value: Found; label: string }[] = [
  { value: 'FOUND', label: '찾았어요' },
  { value: 'PARTLY', label: '일부만 찾았어요' },
  { value: 'NOT_FOUND', label: '못 찾았어요' },
]

/** 의견 보내기. 로그인 없이 한 줄 의견과 질문 하나만 받는다. 이름이나 연락처는 묻지 않는다. */
export function FeedbackPage() {
  const [message, setMessage] = useState('')
  const [found, setFound] = useState<Found | null>(null)
  const send = useMutation({ mutationFn: () => publicApi.sendFeedback({ message, found }) })
  const submit = (e: FormEvent) => {
    e.preventDefault()
    send.mutate()
  }

  if (send.isSuccess) {
    return (
      <div className={auth.page}>
        <div className={auth.card} role="status">
          <h1 className={auth.title}>의견을 받았어요</h1>
          <p>보내 주신 내용은 서비스를 고치는 데 써요. 답장은 따로 드리지 않아요.</p>
          <p className={auth.links}><Link to="/">홈으로</Link></p>
        </div>
      </div>
    )
  }

  return (
    <div className={auth.page}>
      <form className={auth.card} onSubmit={submit}>
        <h1 className={auth.title}>의견 보내기</h1>
        <fieldset className={styles.group}>
          <legend className={styles.label}>찾던 정보를 찾았나요?</legend>
          <div className={styles.chips}>
            {ANSWERS.map((a) => (
              <ToggleChip key={a.value} label={a.label} selected={found === a.value}
                onToggle={() => setFound(found === a.value ? null : a.value)} />
            ))}
          </div>
        </fieldset>
        <div className={styles.group}>
          <label htmlFor="feedback-message" className={styles.label}>불편했던 점이나 바라는 점</label>
          <textarea id="feedback-message" className={styles.textarea} rows={5} maxLength={FEEDBACK_MAX} required
            aria-describedby="feedback-hint" value={message} onChange={(e) => setMessage(e.target.value)} />
          <p id="feedback-hint" className={styles.hint}>
            {message.length}/{FEEDBACK_MAX}자. 이름, 전화번호 같은 개인 정보는 적지 말아 주세요.
          </p>
        </div>
        {send.isError && <p className={auth.error} role="alert">{failureText(send.error)}</p>}
        <Button type="submit" variant="primary" disabled={send.isPending || message.trim() === ''}>
          {send.isPending ? '보내는 중' : '의견 보내기'}
        </Button>
      </form>
    </div>
  )
}
