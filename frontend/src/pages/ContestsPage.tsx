import { useInfiniteQuery } from '@tanstack/react-query'
import { useState } from 'react'
import { Link } from 'react-router'
import { ContestRow, ContestRowSkeleton } from '../entities/contest/ContestRow'
import { activeFilterCount, type ContestSort, EMPTY_FILTERS } from '../entities/contest/filters'
import { contestQueries } from '../entities/contest/queries'
import { ContestCalendar } from '../features/contest-calendar/ContestCalendar'
import { AppliedFilters } from '../features/contest-filter/AppliedFilters'
import { FilterPanel } from '../features/contest-filter/FilterPanel'
import { useContestFilters } from '../features/contest-filter/useContestFilters'
import { Button } from '../shared/ui/Button'
import { LoadMore } from '../shared/ui/LoadMore'
import { SearchBox } from '../shared/ui/SearchBox'
import { Sheet } from '../shared/ui/Sheet'
import { ErrorState, StateMessage } from '../shared/ui/StateMessage'
import { useCurrentYear } from '../shared/lib/useCurrentYear'
import styles from './ContestsPage.module.css'

const SORT_LABEL: Record<ContestSort, string> = {
  deadline: '마감 임박순',
  latest: '최근 등록순',
  prize: '상금 많은순',
}

export function ContestsPage() {
  const { filters, update } = useContestFilters()
  const [sheetOpen, setSheetOpen] = useState(false)
  const query = useInfiniteQuery(contestQueries.list(filters))
  const total = query.data?.pages[0]?.totalCount
  const items = query.data?.pages.flatMap((p) => p.items) ?? []
  const filterCount = activeFilterCount(filters)
  const currentYear = useCurrentYear()
  const calendar = filters.view === 'calendar'
  const reset = () => update({ ...EMPTY_FILTERS, q: filters.q, sort: filters.sort, view: filters.view, month: filters.month })

  return (
    <div className={styles.page}>
      <aside className={styles.side} aria-label="필터">
        <h2 className={styles.sideTitle}>필터</h2>
        <FilterPanel filters={filters} update={update} />
      </aside>

      <section className={styles.main} aria-labelledby="contest-list-title">
        <h1 id="contest-list-title" className="visually-hidden">공모전 목록</h1>
        <div className={styles.searchRow}>
          <SearchBox key={filters.q} initial={filters.q} onSearch={(q) => update({ q })} />
          <Button className={styles.filterButton} onClick={() => setSheetOpen(true)}>
            필터{filterCount > 0 && <span className={styles.count}>{filterCount}</span>}
          </Button>
        </div>

        <div className={styles.toolbar}>
          <p className={styles.total} aria-live="polite">
            {!calendar && total != null ? <><strong>{total.toLocaleString('ko-KR')}</strong>건</> : ' '}
          </p>
          {!calendar && (
            <label className={styles.sort}>
              <span className="visually-hidden">정렬</span>
              <select value={filters.sort} onChange={(e) => update({ sort: e.target.value as ContestSort })}>
                {(Object.keys(SORT_LABEL) as ContestSort[]).map((s) => (
                  <option key={s} value={s}>{SORT_LABEL[s]}</option>
                ))}
              </select>
            </label>
          )}
          <div className={styles.views} role="group" aria-label="보기 방식">
            <button type="button" aria-pressed={!calendar} onClick={() => update({ view: 'list', month: null })}>목록</button>
            <button type="button" aria-pressed={calendar} onClick={() => update({ view: 'calendar' })}>달력</button>
          </div>
        </div>

        <AppliedFilters filters={filters} update={update} onReset={reset} />

        {calendar ? (
          <ContestCalendar filters={filters} update={update} />
        ) : query.isPending ? (
          <ul aria-busy="true" aria-label="공모전을 불러오는 중">
            {Array.from({ length: 6 }, (_, i) => <ContestRowSkeleton key={i} />)}
          </ul>
        ) : query.isError && items.length === 0 ? (
          <ErrorState error={query.error} onRetry={() => query.refetch()} />
        ) : items.length === 0 ? (
          <StateMessage
            title="조건에 맞는 공모전이 없어요"
            action={filterCount > 0 && <Button onClick={reset}>필터 모두 지우기</Button>}
          >
            {emptyHint(filterCount, filters.q)}
          </StateMessage>
        ) : (
          <>
            <ul className={styles.list}>
              {items.map((c) => <ContestRow key={c.id} contest={c} currentYear={currentYear} />)}
            </ul>
            {query.hasNextPage && (
              <LoadMore loading={query.isFetchingNextPage} auto={!query.isError} onLoad={() => query.fetchNextPage()} />
            )}
            {query.isError && <ErrorState error={query.error} onRetry={() => query.fetchNextPage()} />}
          </>
        )}

        <p className={styles.past}><Link to="/contests/past">지난 공모전 보기</Link></p>
      </section>

      <Sheet
        open={sheetOpen}
        title="필터"
        onClose={() => setSheetOpen(false)}
        footer={
          <div className={styles.sheetFooter}>
            <Button onClick={reset} disabled={filterCount === 0}>초기화</Button>
            <Button variant="primary" block onClick={() => setSheetOpen(false)}>
              {total != null ? `${total.toLocaleString('ko-KR')}건 보기` : '결과 보기'}
            </Button>
          </div>
        }
      >
        <FilterPanel filters={filters} update={update} />
      </Sheet>
    </div>
  )
}

/** 결과가 없을 때 다음에 할 일. 필터가 있으면 필터, 검색어만 있으면 검색어를 먼저 권한다. */
function emptyHint(filterCount: number, q: string): string {
  if (filterCount > 0) return '필터를 줄여 보세요.'
  if (q) return '다른 검색어로 찾아보세요.'
  return '새 공고가 올라오면 여기에 보여요.'
}
