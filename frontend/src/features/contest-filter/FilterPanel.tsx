import { useQuery } from '@tanstack/react-query'
import { useId, useState } from 'react'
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
import { isCategoryActive, toggleChild, toggleParent, withoutFamily } from './categorySelection'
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

      <fieldset className={styles.group}>
        <legend className={styles.legend}>분야</legend>
        <div className={styles.chips}>
          {categories.data?.map((c) => (
            <ToggleChip key={c.id} label={c.name} selected={isCategoryActive(filters.category, c)}
              onToggle={() => update({ category: toggleParent(filters.category, c) })} />
          ))}
          {categories.isPending && <p className={styles.hint}>분야를 불러오는 중이에요</p>}
          {categories.isError && <p className={styles.hint}>분야를 불러오지 못했어요</p>}
        </div>
        {/* 고른 대분류마다 소분류를 펼친다. 소분류를 고르면 그 대분류 전체 대신 고른 소분류만 찾는다 */}
        {categories.data?.filter((c) => c.children.length > 0 && isCategoryActive(filters.category, c)).map((c) => (
          <div key={c.id} className={styles.sub} role="group" aria-label={`${c.name} 세부 분야`}>
            <p className={styles.subTitle}>{c.name} 안에서</p>
            <div className={styles.chips}>
              <ToggleChip label="전체" selected={filters.category.includes(c.id)}
                onToggle={() => update({ category: [...withoutFamily(filters.category, c), c.id] })} />
              {c.children.map((child) => (
                <ToggleChip key={child.id} label={child.name} selected={filters.category.includes(child.id)}
                  onToggle={() => update({ category: toggleChild(filters.category, c, child.id) })} />
              ))}
            </div>
          </div>
        ))}
      </fieldset>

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
          <AgeInput key={filters.age ?? 'none'} id={ageId} value={filters.age} onCommit={(age) => update({ age })} />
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

/** 나이는 입력을 마쳤을 때(Enter, 다른 곳 누르기)만 반영한다. 글자마다 목록을 다시 부르거나 입력 중인 값을 지우지 않는다. */
function AgeInput({ id, value, onCommit }: { id: string; value: number | null; onCommit: (age: number | null) => void }) {
  const [text, setText] = useState(value == null ? '' : String(value))
  const commit = () => {
    const n = Number.parseInt(text, 10)
    const next = Number.isInteger(n) && n >= 0 && n <= 150 ? n : null
    if (next == null) setText('')
    if (next !== value) onCommit(next)
  }
  return (
    <input id={id} type="number" inputMode="numeric" min={0} max={150} placeholder="예: 16" value={text}
      onChange={(e) => setText(e.target.value)}
      onBlur={commit}
      onKeyDown={(e) => { if (e.key === 'Enter') commit() }} />
  )
}
