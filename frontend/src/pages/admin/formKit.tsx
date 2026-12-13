import { useId, type ReactNode } from 'react'
import { TextField } from '../../shared/ui/TextField'
import styles from './admin.module.css'

/** 관리자 입력 폼의 작은 부품. 빈 칸은 null로 다룬다(모르는 값은 비워 둔다). */

export function Txt({ label, value, onChange, type = 'text', required, hint, maxLength }: {
  label: string
  value: string | null
  onChange: (value: string | null) => void
  type?: 'text' | 'date' | 'time' | 'url'
  required?: boolean
  hint?: string
  maxLength?: number
}) {
  return (
    <TextField label={required ? `${label} (필수)` : label} type={type} required={required} hint={hint} maxLength={maxLength}
      value={type === 'time' ? (value ?? '').slice(0, 5) : (value ?? '')}
      onChange={(e) => onChange(e.target.value === '' ? null : e.target.value)} />
  )
}

export function Num({ label, value, onChange, hint, step }: {
  label: string
  value: number | null
  onChange: (value: number | null) => void
  hint?: string
  step?: string
}) {
  return (
    <TextField label={label} type="number" inputMode={step ? 'decimal' : 'numeric'} step={step} min={0} hint={hint}
      value={value ?? ''} onChange={(e) => onChange(e.target.value === '' ? null : Number(e.target.value))} />
  )
}

export function Area({ label, value, onChange, maxLength, hint }: {
  label: string
  value: string | null
  onChange: (value: string | null) => void
  maxLength: number
  hint?: string
}) {
  const id = useId()
  return (
    <div className={styles.field}>
      <label htmlFor={id} className={styles.label}>{label}</label>
      <textarea id={id} className={styles.textarea} rows={4} maxLength={maxLength} value={value ?? ''}
        aria-describedby={hint ? `${id}-hint` : undefined}
        onChange={(e) => onChange(e.target.value === '' ? null : e.target.value)} />
      {hint && <p id={`${id}-hint`} className={styles.muted}>{hint}</p>}
    </div>
  )
}

/** 하나 고르기. unknown을 주면 맨 위에 "모름"을 두고 null로 다룬다. */
export function Pick<T extends string>({ label, value, onChange, options, unknown }: {
  label: string
  value: T | null
  onChange: (value: T | null) => void
  options: readonly (readonly [T, string])[]
  unknown?: string
}) {
  const id = useId()
  return (
    <div className={styles.field}>
      <label htmlFor={id} className={styles.label}>{label}</label>
      <select id={id} className={styles.input} value={value ?? ''}
        onChange={(e) => onChange(e.target.value === '' ? null : (e.target.value as T))}>
        {unknown != null && <option value="">{unknown}</option>}
        {options.map(([v, text]) => <option key={v} value={v}>{text}</option>)}
      </select>
    </div>
  )
}

/** 여러 개 고르기. */
export function Checks<T extends string | number>({ legend, values, onChange, options }: {
  legend: string
  values: readonly T[]
  onChange: (values: T[]) => void
  options: readonly (readonly [T, string])[]
}) {
  const toggle = (v: T) => onChange(values.includes(v) ? values.filter((x) => x !== v) : [...values, v])
  return (
    <fieldset className={styles.checks}>
      <legend className={styles.label}>{legend}</legend>
      <div className={styles.checkList}>
        {options.map(([v, text]) => (
          <label key={v} className={styles.check}>
            <input type="checkbox" checked={values.includes(v)} onChange={() => toggle(v)} />
            <span>{text}</span>
          </label>
        ))}
      </div>
    </fieldset>
  )
}

export function Check({ label, checked, onChange }: { label: string; checked: boolean; onChange: (checked: boolean) => void }) {
  return (
    <label className={styles.check}>
      <input type="checkbox" checked={checked} onChange={(e) => onChange(e.target.checked)} />
      <span>{label}</span>
    </label>
  )
}

export function Section({ title, children }: { title: string; children: ReactNode }) {
  const id = useId()
  return (
    <section className={styles.panel} aria-labelledby={id}>
      <h2 id={id} className={styles.heading}>{title}</h2>
      <div className={styles.grid}>{children}</div>
    </section>
  )
}
