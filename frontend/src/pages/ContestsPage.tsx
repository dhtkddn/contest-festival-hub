import { useInfiniteQuery } from '@tanstack/react-query'
import { useEffect, useRef, useState } from 'react'
import { ContestRow, ContestRowSkeleton } from '../entities/contest/ContestRow'
import { activeFilterCount, type ContestSort, EMPTY_FILTERS } from '../entities/contest/filters'
import { contestQueries } from '../entities/contest/queries'
import { AppliedFilters } from '../features/contest-filter/AppliedFilters'
import { FilterPanel } from '../features/contest-filter/FilterPanel'
import { useContestFilters } from '../features/contest-filter/useContestFilters'
import { Button } from '../shared/ui/Button'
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
  const reset = () => update({ ...EMPTY_FILTERS, q: filters.q, sort: filters.sort })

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
            {total != null ? <><strong>{total.toLocaleString('ko-KR')}</strong>건</> : ' '}
          </p>
          <label className={styles.sort}>
            <span className="visually-hidden">정렬</span>
            <select value={filters.sort} onChange={(e) => update({ sort: e.target.value as ContestSort })}>
              {(Object.keys(SORT_LABEL) as ContestSort[]).map((s) => (
                <option key={s} value={s}>{SORT_LABEL[s]}</option>
              ))}
            </select>
          </label>
        </div>

        <AppliedFilters filters={filters} update={update} onReset={reset} />

        {query.isPending ? (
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

function SearchBox({ initial, onSearch }: { initial: string; onSearch: (q: string) => void }) {
  const [value, setValue] = useState(initial)
  return (
    <form role="search" className={styles.search} onSubmit={(e) => { e.preventDefault(); onSearch(value.trim()) }}>
      <label htmlFor="contest-q" className="visually-hidden">공모전 이름이나 주최 기관 검색</label>
      <input id="contest-q" type="search" value={value} placeholder="공모전 이름, 주최 기관" enterKeyHint="search"
        onChange={(e) => setValue(e.target.value)} />
      <button type="submit" className={styles.searchButton} aria-label="검색">
        <svg aria-hidden="true" width="20" height="20" viewBox="0 0 20 20">
          <circle cx="9" cy="9" r="5.5" fill="none" stroke="currentColor" strokeWidth="1.8" />
          <path d="M13 13l4 4" stroke="currentColor" strokeWidth="1.8" strokeLinecap="round" />
        </svg>
      </button>
    </form>
  )
}

/**
 * 화면 끝에 닿으면 다음 쪽을 불러온다. 버튼도 남겨 두어 키보드·낭독기로도 넘길 수 있다.
 * 실패한 뒤에는 자동으로 다시 부르지 않는다(끝없이 요청하지 않도록). 그때는 "다시 불러오기"를 눌러야 한다.
 */
function LoadMore({ loading, auto, onLoad }: { loading: boolean; auto: boolean; onLoad: () => void }) {
  const ref = useRef<HTMLDivElement>(null)
  const load = useRef(onLoad)
  useEffect(() => {
    load.current = onLoad
  })
  useEffect(() => {
    const el = ref.current
    if (!el || !auto || loading || typeof IntersectionObserver === 'undefined') return
    const io = new IntersectionObserver((entries) => {
      if (entries.some((e) => e.isIntersecting)) load.current()
    }, { rootMargin: '200px' })
    io.observe(el)
    return () => io.disconnect()
  }, [auto, loading])
  return (
    <div ref={ref} className={styles.more}>
      <Button onClick={onLoad} disabled={loading}>{loading ? '불러오는 중이에요' : '더 보기'}</Button>
    </div>
  )
}
