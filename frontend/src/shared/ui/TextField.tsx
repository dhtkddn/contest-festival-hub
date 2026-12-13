import { useId, type InputHTMLAttributes } from 'react'
import styles from './TextField.module.css'

/** 이름표가 있는 입력 칸. 도움말과 오류는 입력 칸에 이어 읽히도록 aria-describedby로 묶는다. */
export function TextField({ label, hint, error, ...rest }: InputHTMLAttributes<HTMLInputElement> & {
  label: string
  hint?: string
  error?: string | null
}) {
  const id = useId()
  const described = [hint ? `${id}-hint` : null, error ? `${id}-error` : null].filter(Boolean).join(' ') || undefined
  return (
    <div className={styles.field}>
      <label htmlFor={id} className={styles.label}>{label}</label>
      <input id={id} className={styles.input} aria-describedby={described} aria-invalid={error ? true : undefined} {...rest} />
      {hint && <p id={`${id}-hint`} className={styles.hint}>{hint}</p>}
      {error && <p id={`${id}-error`} className={styles.error} role="alert">{error}</p>}
    </div>
  )
}
