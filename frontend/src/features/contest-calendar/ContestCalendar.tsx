import { useQuery } from '@tanstack/react-query'
import { useState } from 'react'
import { ContestRow } from '../../entities/contest/ContestRow'
import type { ContestFilters } from '../../entities/contest/filters'
import { formatDate } from '../../entities/contest/labels'
import { contestQueries } from '../../entities/contest/queries'
import { todayInSeoul } from '../../entities/festival/period'
import { Button } from '../../shared/ui/Button'
import { ErrorState } from '../../shared/ui/StateMessage'
import { monthGrid, shiftMonth } from './monthGrid'
import styles from './ContestCalendar.module.css'

const WEEKDAYS = ['일', '월', '화', '수', '목', '금', '토']

/**
 * 공고 달력(CT-13). 날짜 칸에는 그날 마감하는 공모전 수를 적고, 날짜를 누르면 아래에 그날 마감 목록이 나온다.
 * 달력은 보는 방법의 하나이고, 달 전체 목록을 아래에 항상 함께 둔다(낭독기·작은 화면용).
 */
export function ContestCalendar({ filters, update }: {
  filters: ContestFilters
  update: (patch: Partial<ContestFilters>) => void
}) {
  const [today] = useState(() => todayInSeoul())
  const thisMonth = today.slice(0, 7)
  const month = filters.month ?? thisMonth
  const [picked, setPicked] = useState<string | null>(null)
  const query = useQuery(contestQueries.calendar(filters, month))
  const year = Number(today.slice(0, 4))
  const [y, m] = month.split('-').map(Number)

  // 다른 달의 응답이 잠깐 남아 있을 수 있어(부드러운 전환용) 이 달 것만 센다
  const items = (query.data?.items ?? []).filter((c) => c.applyEndDate.startsWith(month))
  const byDay = new Map<string, typeof items>()
  for (const c of items) byDay.set(c.applyEndDate, [...(byDay.get(c.applyEndDate) ?? []), c])
  const day = picked?.startsWith(month) ? picked : null
  const shown = day ? byDay.get(day) ?? [] : items
  const showMonth = (next: string | null) => { setPicked(null); update({ month: next }) }

  return (
    <div className={styles.calendar}>
      <div className={styles.nav}>
        <Button onClick={() => showMonth(shiftMonth(month, -1))} aria-label="이전 달">‹</Button>
        <h2 className={styles.month} aria-live="polite">{y}년 {m}월</h2>
        <Button onClick={() => showMonth(shiftMonth(month, 1))} aria-label="다음 달">›</Button>
        {month !== thisMonth && <Button variant="text" onClick={() => showMonth(null)}>이번 달</Button>}
      </div>

      {query.isError ? (
        <ErrorState error={query.error} onRetry={() => query.refetch()} />
      ) : (
        <>
          <div className={styles.grid} role="group" aria-label={`${y}년 ${m}월 마감 달력`}>
            {WEEKDAYS.map((w) => <span key={w} className={styles.weekday} aria-hidden="true">{w}</span>)}
            {monthGrid(month).map((date, i) => {
              if (!date) return <span key={`blank-${i}`} />
              const n = byDay.get(date)?.length ?? 0
              const d = Number(date.slice(8))
              return (
                <button key={date} type="button" className={styles.day} disabled={n === 0}
                  data-today={date === today || undefined} data-past={date < today || undefined}
                  aria-pressed={day === date} aria-label={`${m}월 ${d}일, 마감 ${n}건`}
                  onClick={() => setPicked(day === date ? null : date)}>
                  <span className={styles.num}>{d}</span>
                  {n > 0 && <span className={styles.count}>{n}건</span>}
                </button>
              )
            })}
          </div>

          <section aria-live="polite" aria-labelledby="calendar-list-title">
            <div className={styles.listHead}>
              <h3 id="calendar-list-title" className={styles.listTitle}>
                {day ? `${formatDate(day, year)} 마감` : `${m}월 마감`} <strong>{shown.length}</strong>건
              </h3>
              {day && <Button variant="text" onClick={() => setPicked(null)}>{m}월 전체 보기</Button>}
            </div>
            {query.isPending ? (
              <p className={styles.hint}>달력을 불러오는 중이에요</p>
            ) : shown.length === 0 ? (
              <p className={styles.hint}>이 달에 마감하는 공모전이 없어요. 다른 달을 보거나 필터를 줄여 보세요.</p>
            ) : (
              <ul className={styles.list}>
                {shown.map((c) => <ContestRow key={c.id} contest={c} currentYear={year} />)}
              </ul>
            )}
          </section>
        </>
      )}
    </div>
  )
}
