import { useInfiniteQuery } from '@tanstack/react-query'
import { Link } from 'react-router'
import { ContestRow, ContestRowSkeleton } from '../entities/contest/ContestRow'
import { EMPTY_FILTERS, SCHOOL_LEVELS, toSearchParams } from '../entities/contest/filters'
import { SCHOOL_LEVEL_LABEL } from '../entities/contest/labels'
import { contestQueries } from '../entities/contest/queries'
import { useMyLevel } from '../entities/contest/useMyLevel'
import { ToggleChip } from '../shared/ui/Chip'
import { ErrorState, StateMessage } from '../shared/ui/StateMessage'
import { useCurrentYear } from '../shared/lib/useCurrentYear'
import styles from './HomePage.module.css'

const SHOW = 5

export function HomePage() {
  const [level, setLevel] = useMyLevel()
  const base = { ...EMPTY_FILTERS, level: level ? [level] : [] }
  const closing = useInfiniteQuery(contestQueries.list(base))
  const latest = useInfiniteQuery(contestQueries.list({ ...base, sort: 'latest' }))
  const year = useCurrentYear()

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
            <ToggleChip key={l} label={SCHOOL_LEVEL_LABEL[l]} selected={level === l} onToggle={() => setLevel(l)} />
          ))}
        </div>
        <p className={styles.levelHint}>고른 학교급은 이 기기에만 저장돼요.</p>
      </section>

      <div className={styles.columns}>
        <section aria-labelledby="closing-title">
          <div className={styles.sectionHead}>
            <h2 id="closing-title" className={styles.h2}>이번 주 마감</h2>
            <Link to={listLink()} className={styles.more}>전체 보기</Link>
          </div>
          {closing.isPending ? (
            <ul aria-busy="true" aria-label="불러오는 중">{[0, 1, 2].map((i) => <ContestRowSkeleton key={i} />)}</ul>
          ) : closing.isError ? (
            <ErrorState error={closing.error} onRetry={() => closing.refetch()} />
          ) : thisWeek.length === 0 ? (
            <StateMessage title="이번 주 마감하는 공모전이 없어요" action={<Link to={listLink()} className={styles.more}>전체 목록 보기</Link>} />
          ) : (
            <ul className={styles.list}>{thisWeek.map((c) => <ContestRow key={c.id} contest={c} currentYear={year} />)}</ul>
          )}
        </section>

        <section aria-labelledby="fresh-title">
          <div className={styles.sectionHead}>
            <h2 id="fresh-title" className={styles.h2}>새로 올라온 공모전</h2>
            <Link to={listLink('latest')} className={styles.more}>전체 보기</Link>
          </div>
          {latest.isPending ? (
            <ul aria-busy="true" aria-label="불러오는 중">{[0, 1, 2].map((i) => <ContestRowSkeleton key={i} />)}</ul>
          ) : latest.isError ? (
            <ErrorState error={latest.error} onRetry={() => latest.refetch()} />
          ) : fresh.length === 0 ? (
            <StateMessage title="아직 올라온 공모전이 없어요" />
          ) : (
            <ul className={styles.list}>{fresh.map((c) => <ContestRow key={c.id} contest={c} currentYear={year} />)}</ul>
          )}
        </section>
      </div>

      <Link to="/festivals" className={styles.festival}>
        <span className={styles.festivalTitle}>지역 축제 찾기</span>
        <span className={styles.festivalBody}>지도에서 시도를 눌러 이번 주 열리는 축제를 볼 수 있어요.</span>
      </Link>
    </div>
  )
}
