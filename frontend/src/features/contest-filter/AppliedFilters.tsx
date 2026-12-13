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
  const categoryName = (id: number) => categories.data?.find((c) => c.id === id)?.name ?? '분야'

  return (
    <div className={styles.row} aria-label="적용한 필터">
      {filters.level.map((v) => (
        <RemovableChip key={`l${v}`} label={SCHOOL_LEVEL_LABEL[v]} onRemove={() => update({ level: filters.level.filter((x) => x !== v) })} />
      ))}
      {filters.category.map((v) => (
        <RemovableChip key={`c${v}`} label={categoryName(v)} onRemove={() => update({ category: filters.category.filter((x) => x !== v) })} />
      ))}
      {filters.participation.map((v) => (
        <RemovableChip key={`p${v}`} label={PARTICIPATION_LABEL[v]} onRemove={() => update({ participation: filters.participation.filter((x) => x !== v) })} />
      ))}
      {filters.mode.map((v) => (
        <RemovableChip key={`m${v}`} label={PROGRESS_MODE_LABEL[v]} onRemove={() => update({ mode: filters.mode.filter((x) => x !== v) })} />
      ))}
      {filters.hostType.map((v) => (
        <RemovableChip key={`h${v}`} label={HOST_TYPE_LABEL[v]} onRemove={() => update({ hostType: filters.hostType.filter((x) => x !== v) })} />
      ))}
      {filters.noRegionLimit && <RemovableChip label="지역 제한 없음" onRemove={() => update({ noRegionLimit: false })} />}
      {filters.age != null && <RemovableChip label={`만 ${filters.age}세`} onRemove={() => update({ age: null })} />}
      <Button variant="text" onClick={onReset}>모두 지우기</Button>
    </div>
  )
}
