import { useQuery } from '@tanstack/react-query'
import { activeFilterCount, type ContestFilters } from '../../entities/contest/filters'
import { HOST_TYPE_LABEL, PARTICIPATION_LABEL, PROGRESS_MODE_LABEL, SCHOOL_LEVEL_LABEL } from '../../entities/contest/labels'
import { contestQueries } from '../../entities/contest/queries'
import { Button } from '../../shared/ui/Button'
import { RemovableChip } from '../../shared/ui/Chip'
import styles from './AppliedFilters.module.css'

/** 적용된 필터를 칩으로 보여 주고 하나씩 지운다(9.3). */
export function AppliedFilters({ filters, update, onReset }: {
  filters: ContestFilters
  update: (patch: Partial<ContestFilters>) => void
  onReset: () => void
}) {
  const categories = useQuery(contestQueries.categories())
  if (activeFilterCount(filters) === 0) return null
  const categoryName = (id: number) =>
    categories.data?.flatMap((c) => [c, ...c.children]).find((c) => c.id === id)?.name ?? '분야'

  const chips: { key: string; label: string; patch: Partial<ContestFilters> }[] = [
    ...filters.level.map((v) => ({ key: `l${v}`, label: SCHOOL_LEVEL_LABEL[v], patch: { level: without(filters.level, v) } })),
    ...filters.category.map((v) => ({ key: `c${v}`, label: categoryName(v), patch: { category: without(filters.category, v) } })),
    ...filters.participation.map((v) => ({ key: `p${v}`, label: PARTICIPATION_LABEL[v], patch: { participation: without(filters.participation, v) } })),
    ...filters.mode.map((v) => ({ key: `m${v}`, label: PROGRESS_MODE_LABEL[v], patch: { mode: without(filters.mode, v) } })),
    ...filters.hostType.map((v) => ({ key: `h${v}`, label: HOST_TYPE_LABEL[v], patch: { hostType: without(filters.hostType, v) } })),
  ]
  if (filters.noRegionLimit) chips.push({ key: 'region', label: '지역 제한 없음', patch: { noRegionLimit: false } })
  if (filters.age != null) chips.push({ key: 'age', label: `만 ${filters.age}세`, patch: { age: null } })

  return (
    <div className={styles.row} aria-label="적용한 필터">
      {chips.map((chip) => (
        <RemovableChip key={chip.key} label={chip.label} onRemove={() => update(chip.patch)} />
      ))}
      <Button variant="text" onClick={onReset}>모두 지우기</Button>
    </div>
  )
}

function without<T>(values: T[], value: T): T[] {
  return values.filter((x) => x !== value)
}
