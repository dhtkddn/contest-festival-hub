import { type FestivalFilters, PERIOD_LABEL, type PeriodKey } from '../../entities/festival/period'
import { ToggleChip } from '../../shared/ui/Chip'
import styles from './PeriodPicker.module.css'

const ORDER: PeriodKey[] = ['all', 'weekend', 'this-month', 'next-month', 'custom']

/** 기간 고르기(FE-03). 직접 선택을 누르면 날짜 칸 두 개가 나온다. */
export function PeriodPicker({ filters, today, update }: {
  filters: FestivalFilters
  today: string
  update: (patch: Partial<FestivalFilters>) => void
}) {
  const pick = (period: PeriodKey) =>
    update(period === 'custom' ? { period, from: filters.from ?? today, to: filters.to } : { period, from: null, to: null })
  return (
    <div className={styles.picker}>
      <div className={styles.chips} role="group" aria-label="기간">
        {ORDER.map((p) => (
          <ToggleChip key={p} label={PERIOD_LABEL[p]} selected={filters.period === p} onToggle={() => pick(p)} />
        ))}
      </div>
      {filters.period === 'custom' && (
        <div className={styles.dates}>
          <label>
            <span>시작</span>
            <input type="date" value={filters.from ?? ''} max={filters.to ?? undefined}
              onChange={(e) => update({ from: e.target.value || null })} />
          </label>
          <label>
            <span>끝</span>
            <input type="date" value={filters.to ?? ''} min={filters.from ?? undefined}
              onChange={(e) => update({ to: e.target.value || null })} />
          </label>
        </div>
      )}
    </div>
  )
}
