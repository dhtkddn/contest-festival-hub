import { useQuery } from '@tanstack/react-query'
import { useState } from 'react'
import { Link, useSearchParams } from 'react-router'
import { formatDate, formatTime } from '../entities/contest/labels'
import { todayInSeoul } from '../entities/festival/period'
import { meQueries } from '../entities/member/api'
import { RequireMember } from '../features/auth/RequireMember'
import { daysInMonth } from '../features/bookmark/calendarDays'
import { monthGrid, shiftMonth } from '../features/contest-calendar/monthGrid'
import cal from '../features/contest-calendar/ContestCalendar.module.css'
import type { Schemas } from '../shared/api/client'
import { Button } from '../shared/ui/Button'
import { ErrorState } from '../shared/ui/StateMessage'
import styles from './MyPages.module.css'

type Item = Schemas['CalendarRow']
const WEEKDAYS = ['일', '월', '화', '수', '목', '금', '토']

export function MyCalendarPage() {
  return (
    <div className={styles.page}>
      <h1 className={styles.title}>내 달력</h1>
      <RequireMember what="내 달력을 보려면">
        <MyCalendar />
      </RequireMember>
    </div>
  )
}

/** 찜한 공모전의 마감·일정과 찜한 축제를 달 단위로 본다. 달은 주소에 담아 뒤로 가기가 되게 한다. */
function MyCalendar() {
  const [today] = useState(() => todayInSeoul())
  const [params, setParams] = useSearchParams()
  const thisMonth = today.slice(0, 7)
  const asked = params.get('month')
  const month = asked && /^\d{4}-(0[1-9]|1[0-2])$/.test(asked) ? asked : thisMonth
  const [picked, setPicked] = useState<string | null>(null)
  const query = useQuery(meQueries.calendar(month))
  const year = Number(today.slice(0, 4))
  const [y, m] = month.split('-').map(Number)

  // 달을 바꾸는 동안 앞 달의 응답이 잠깐 남아 있을 수 있어 이 달 것만 쓴다
  const items = query.data?.month === month ? query.data.items : []
  const byDay = new Map<string, Item[]>()
  // 긴 축제가 달력을 숫자로 뒤덮지 않게, 숫자는 시작하는 날(이어져 온 것은 1일)에만 적고 나머지 날은 줄로 표시한다
  const startsOn = new Map<string, number>()
  for (const item of items) {
    const days = daysInMonth(item, month)
    for (const d of days) byDay.set(d, [...(byDay.get(d) ?? []), item])
    if (days[0]) startsOn.set(days[0], (startsOn.get(days[0]) ?? 0) + 1)
  }
  const day = picked?.startsWith(month) ? picked : null
  const shown = day ? byDay.get(day) ?? [] : items
  const showMonth = (next: string) => {
    setPicked(null)
    setParams(next === thisMonth ? {} : { month: next })
  }

  return (
    <div className={styles.calendar}>
      <div className={cal.nav}>
        <Button onClick={() => showMonth(shiftMonth(month, -1))} aria-label="이전 달">‹</Button>
        <h2 className={cal.month} aria-live="polite">{y}년 {m}월</h2>
        <Button onClick={() => showMonth(shiftMonth(month, 1))} aria-label="다음 달">›</Button>
        {month !== thisMonth && <Button variant="text" onClick={() => showMonth(thisMonth)}>이번 달</Button>}
      </div>

      {query.isError ? (
        <ErrorState error={query.error} onRetry={() => query.refetch()} subject="내 달력을" />
      ) : (
        <>
          <div className={cal.grid} role="group" aria-label={`${y}년 ${m}월 내 일정 달력`}>
            {WEEKDAYS.map((w) => <span key={w} className={cal.weekday} aria-hidden="true">{w}</span>)}
            {monthGrid(month).map((date, i) => {
              if (!date) return <span key={`blank-${i}`} />
              const n = byDay.get(date)?.length ?? 0
              const d = Number(date.slice(8))
              return (
                <button key={date} type="button" className={cal.day} disabled={n === 0}
                  data-today={date === today || undefined} data-past={date < today || undefined}
                  aria-pressed={day === date} aria-label={`${m}월 ${d}일, 일정 ${n}건`}
                  onClick={() => setPicked(day === date ? null : date)}>
                  <span className={cal.num}>{d}</span>
                  {startsOn.has(date)
                    ? <span className={cal.count}>{startsOn.get(date)}건</span>
                    : n > 0 && <span className={styles.ongoing} aria-hidden="true" />}
                </button>
              )
            })}
          </div>

          <section aria-live="polite" aria-labelledby="my-calendar-list">
            <div className={cal.listHead}>
              <h3 id="my-calendar-list" className={cal.listTitle}>
                {day ? formatDate(day, year) : `${m}월`} 일정 <strong>{shown.length}</strong>건
              </h3>
              {day && <Button variant="text" onClick={() => setPicked(null)}>{m}월 전체 보기</Button>}
            </div>
            {query.isPending ? (
              <p className={cal.hint}>달력을 불러오는 중이에요</p>
            ) : shown.length === 0 ? (
              <p className={cal.hint}>
                이 달에는 찜한 일정이 없어요. <Link to="/contests">공모전</Link>이나 <Link to="/festivals">축제</Link>를 찜하면 여기에 나와요.
              </p>
            ) : (
              <ul className={styles.events}>
                {shown.map((item) => (
                  <li key={`${item.type}-${item.id}-${item.kind}-${item.startDate}`}>
                    <Link to={`/${item.type === 'CONTEST' ? 'contests' : 'festivals'}/${item.id}`} className={styles.event}>
                      <span className={styles.when}>
                        {formatDate(item.startDate, year)}
                        {item.endDate && item.endDate !== item.startDate && ` ~ ${formatDate(item.endDate, year)}`}
                        {item.time && ` ${formatTime(item.time)}`}
                      </span>
                      <span className={styles.eventTitle}>{item.title}</span>
                      <span className={styles.kind} data-kind={kindTone(item)}>
                        {item.label}
                      </span>
                    </Link>
                  </li>
                ))}
              </ul>
            )}
          </section>
        </>
      )}
    </div>
  )
}

/** 일정 표시 색: 접수 마감, 축제, 그 밖의 공모전 일정 */
function kindTone(item: Item): 'deadline' | 'festival' | 'schedule' {
  if (item.kind === 'APPLY_END') return 'deadline'
  if (item.type === 'FESTIVAL') return 'festival'
  return 'schedule'
}
