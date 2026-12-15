import { useInfiniteQuery } from '@tanstack/react-query'
import { useState, type ReactNode } from 'react'
import { Link } from 'react-router'
import { ContestRow, ContestRowSkeleton } from '../entities/contest/ContestRow'
import { EMPTY_FILTERS, SCHOOL_LEVELS, toSearchParams } from '../entities/contest/filters'
import { SCHOOL_LEVEL_LABEL } from '../entities/contest/labels'
import { contestQueries } from '../entities/contest/queries'
import { track } from '../shared/analytics/track'
import { useMyLevel } from '../entities/contest/useMyLevel'
import { ToggleChip } from '../shared/ui/Chip'
import { ErrorState, StateMessage } from '../shared/ui/StateMessage'
import type { Schemas } from '../shared/api/client'
import { useCurrentYear } from '../shared/lib/useCurrentYear'
import styles from './HomePage.module.css'

const SHOW = 5

type Summary = Schemas['ContestSummary']

export function HomePage() {
  const [level, setLevel] = useMyLevel()
  const base = { ...EMPTY_FILTERS, level: level ? [level] : [] }
  const closing = useInfiniteQuery(contestQueries.list(base))
  const latest = useInfiniteQuery(contestQueries.list({ ...base, sort: 'latest' }))
  const year = useCurrentYear()
  // 좁은 화면에서는 위 칸("이번 주 마감")의 높이가 건수에 따라 달라진다. 처음 한 번은 그 높이가
  // 정해진 뒤에 아래를 그려야 보이던 내용이 밀리지 않는다. 넓은 화면은 두 칸이 나란히 있어 기다리지 않는다.
  const closingSettled = useSettledOnce(closing)
  const latestSettled = useSettledOnce(latest)
  const showFresh = closingSettled || isWideScreen()
  const showFestival = closingSettled && latestSettled

  const thisWeek = (closing.data?.pages[0]?.items ?? []).filter((c) => c.status === 'OPEN' && c.dDay <= 7).slice(0, SHOW)
  const fresh = (latest.data?.pages[0]?.items ?? []).slice(0, SHOW)
  const listLink = (sort?: 'latest') => `/contests?${toSearchParams({ ...base, sort: sort ?? 'deadline' })}`

  return (
    <div className={styles.page}>
      <section className={styles.level} aria-labelledby="level-title">
        <h1 id="level-title" className={styles.levelTitle}>누구를 위한 공모전을 찾을까요?</h1>
        <div className={styles.levelChips}>
          <ToggleChip label="전체" selected={level == null} onToggle={() => setLevel(null)} />
          {SCHOOL_LEVELS.map((l) => (
            <ToggleChip key={l} label={SCHOOL_LEVEL_LABEL[l]} selected={level === l} onToggle={() => { setLevel(l); track('SCHOOL_LEVEL_PICK', { level: l }) }} />
          ))}
        </div>
        <p className={styles.levelHint}>고른 학교급은 이 기기에만 저장돼요.</p>
      </section>

      <div className={styles.columns}>
        <ContestSection
          id="closing-title"
          title="이번 주 마감"
          moreLink={listLink()}
          query={closing}
          items={thisWeek}
          currentYear={year}
          empty={<StateMessage title="이번 주 마감하는 공모전이 없어요" action={<Link to={listLink()} className={styles.more}>전체 목록 보기</Link>} />}
        />
        {showFresh && <ContestSection
          id="fresh-title"
          title="새로 올라온 공모전"
          moreLink={listLink('latest')}
          query={latest}
          items={fresh}
          currentYear={year}
          empty={<StateMessage title="아직 올라온 공모전이 없어요" />}
        />}
      </div>

      {showFestival && (
        <Link to="/festivals" className={styles.festival}>
          <span className={styles.festivalTitle}>지역 축제 찾기</span>
          <span className={styles.festivalBody}>지도에서 시도를 눌러 이번 주 열리는 축제를 볼 수 있어요.</span>
        </Link>
      )}
    </div>
  )
}

/**
 * 목록이 처음 한 번 정해졌는지. 그 뒤로는 학교급을 바꿔 다시 불러도 true로 남아 아래 칸이 사라졌다 나타나지 않는다.
 * 연결이 끊겨 요청이 멈춘 경우(paused)도 정해진 것으로 본다(아래 내용이 끝내 안 나오는 일이 없게).
 */
function useSettledOnce(query: { isPending: boolean; fetchStatus: string }): boolean {
  const [settled, setSettled] = useState(false)
  const now = !query.isPending || query.fetchStatus === 'paused'
  if (now && !settled) setSettled(true)
  return settled || now
}

function isWideScreen(): boolean {
  return typeof window.matchMedia === 'function' && window.matchMedia('(min-width: 1024px)').matches
}

/** 홈의 짧은 목록 한 칸. 불러오는 중·오류·빈 목록을 두 칸이 같은 모양으로 보여 준다. */
function ContestSection({ id, title, moreLink, query, items, currentYear, empty }: {
  id: string
  title: string
  moreLink: string
  query: { isPending: boolean; isError: boolean; error: unknown; refetch: () => unknown }
  items: Summary[]
  currentYear: number
  empty: ReactNode
}) {
  let content: ReactNode
  if (query.isPending) {
    // 실제 목록과 같은 수, 같은 간격으로 자리를 잡아 둔다(내용이 오면서 아래가 밀리지 않게)
    content = <ul className={styles.list} aria-busy="true" aria-label="불러오는 중">{Array.from({ length: SHOW }, (_, i) => <ContestRowSkeleton key={i} />)}</ul>
  } else if (query.isError) {
    content = <ErrorState error={query.error} onRetry={() => query.refetch()} />
  } else if (items.length === 0) {
    content = empty
  } else {
    content = <ul className={styles.list}>{items.map((c) => <ContestRow key={c.id} contest={c} currentYear={currentYear} />)}</ul>
  }

  return (
    <section aria-labelledby={id}>
      <div className={styles.sectionHead}>
        <h2 id={id} className={styles.h2}>{title}</h2>
        <Link to={moreLink} className={styles.more}>전체 보기</Link>
      </div>
      {content}
    </section>
  )
}
