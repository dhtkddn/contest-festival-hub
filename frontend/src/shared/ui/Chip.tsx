import styles from './Chip.module.css'

/** 켜고 끄는 선택 칩(필터 고르기). */
export function ToggleChip({ label, selected, onToggle }: { label: string; selected: boolean; onToggle: () => void }) {
  return (
    <button type="button" className={styles.chip} aria-pressed={selected} onClick={onToggle}>
      {label}
    </button>
  )
}

/** 적용된 필터 칩. 누르면 그 필터 하나만 지운다. */
export function RemovableChip({ label, onRemove }: { label: string; onRemove: () => void }) {
  return (
    <button type="button" className={`${styles.chip} ${styles.applied}`} onClick={onRemove} aria-label={`${label} 필터 지우기`}>
      {label}
      <svg aria-hidden="true" width="12" height="12" viewBox="0 0 12 12">
        <path d="M3 3l6 6M9 3l-6 6" stroke="currentColor" strokeWidth="1.6" strokeLinecap="round" />
      </svg>
    </button>
  )
}
