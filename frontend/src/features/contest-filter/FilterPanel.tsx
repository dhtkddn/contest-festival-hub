import { useQuery } from '@tanstack/react-query'
import { useId } from 'react'
import {
  type ContestFilters,
  HOST_TYPES,
  PARTICIPATION_TYPES,
  PROGRESS_MODES,
  SCHOOL_LEVELS,
} from '../../entities/contest/filters'
import { HOST_TYPE_LABEL, PARTICIPATION_LABEL, PROGRESS_MODE_LABEL, SCHOOL_LEVEL_LABEL } from '../../entities/contest/labels'
import { contestQueries } from '../../entities/contest/queries'
import { ToggleChip } from '../../shared/ui/Chip'
import { toggle } from './useContestFilters'
import styles from './FilterPanel.module.css'

interface Props {
  filters: ContestFilters
  update: (patch: Partial<ContestFilters>) => void
}

/** 필터 고르기. 모바일은 아래 시트 안에, PC는 왼쪽 고정 영역에 같은 내용을 그린다. */
export function FilterPanel({ filters, update }: Props) {
  const categories = useQuery(contestQueries.categories())
  const ageId = useId()

  return (
    <div className={styles.panel}>
      <Group title="학교급">
        {SCHOOL_LEVELS.map((v) => (
          <ToggleChip key={v} label={SCHOOL_LEVEL_LABEL[v]} selected={filters.level.includes(v)}
            onToggle={() => update({ level: toggle(filters.level, v) })} />
        ))}
      </Group>

      <Group title="분야">
        {categories.data?.map((c) => (
          <ToggleChip key={c.id} label={c.name} selected={filters.category.includes(c.id)}
            onToggle={() => update({ category: toggle(filters.category, c.id) })} />
        ))}
        {categories.isPending && <p className={styles.hint}>분야를 불러오는 중이에요</p>}
        {categories.isError && <p className={styles.hint}>분야를 불러오지 못했어요</p>}
      </Group>

      <Group title="참가 형태">
        {PARTICIPATION_TYPES.map((v) => (
          <ToggleChip key={v} label={PARTICIPATION_LABEL[v]} selected={filters.participation.includes(v)}
            onToggle={() => update({ participation: toggle(filters.participation, v) })} />
        ))}
      </Group>

      <Group title="진행 방식">
        {PROGRESS_MODES.map((v) => (
          <ToggleChip key={v} label={PROGRESS_MODE_LABEL[v]} selected={filters.mode.includes(v)}
            onToggle={() => update({ mode: toggle(filters.mode, v) })} />
        ))}
      </Group>

      <Group title="주최">
        {HOST_TYPES.map((v) => (
          <ToggleChip key={v} label={HOST_TYPE_LABEL[v]} selected={filters.hostType.includes(v)}
            onToggle={() => update({ hostType: toggle(filters.hostType, v) })} />
        ))}
      </Group>

      <fieldset className={styles.group}>
        <legend className={styles.legend}>참가 조건</legend>
        <label className={styles.check}>
          <input type="checkbox" checked={filters.noRegionLimit}
            onChange={(e) => update({ noRegionLimit: e.target.checked })} />
          사는 지역 제한이 없는 것만
        </label>
        <div className={styles.age}>
          <label htmlFor={ageId}>만 나이</label>
          <input id={ageId} type="number" inputMode="numeric" min={0} max={150} placeholder="예: 16"
            value={filters.age ?? ''}
            onChange={(e) => {
              const n = Number.parseInt(e.target.value, 10)
              update({ age: Number.isInteger(n) && n >= 0 && n <= 150 ? n : null })
            }} />
          <span className={styles.hint}>나이 제한을 모르는 공모전도 함께 보여요</span>
        </div>
      </fieldset>
    </div>
  )
}

function Group({ title, children }: { title: string; children: React.ReactNode }) {
  return (
    <fieldset className={styles.group}>
      <legend className={styles.legend}>{title}</legend>
      <div className={styles.chips}>{children}</div>
    </fieldset>
  )
}
