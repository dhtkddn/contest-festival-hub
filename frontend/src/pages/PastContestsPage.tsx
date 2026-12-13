import { useInfiniteQuery } from '@tanstack/react-query'
import { Link, useSearchParams } from 'react-router'
import { ContestRow, ContestRowSkeleton } from '../entities/contest/ContestRow'
import { contestQueries } from '../entities/contest/queries'
import { useCurrentYear } from '../shared/lib/useCurrentYear'
import { LoadMore } from '../shared/ui/LoadMore'
import { SearchBox } from '../shared/ui/SearchBox'
import { ErrorState, StateMessage } from '../shared/ui/StateMessage'
import styles from './PastContestsPage.module.css'

/** 지난 공모전(S04). 마감된 공모전을 최근 것부터 보여 준다. 내년 일정을 짐작할 때 쓴다. */
export function PastContestsPage() {
  const [params, setParams] = useSearchParams()
  const q = (params.get('q') ?? '').trim()
  const query = useInfiniteQuery(contestQueries.past(q))
  const items = query.data?.pages.flatMap((p) => p.items) ?? []
  const total = query.data?.pages[0]?.totalCount
  const year = useCurrentYear()

  return (
    <div className={styles.page}>
      <header className={styles.head}>
        <h1 className={styles.title}>지난 공모전</h1>
        <Link to="/contests" className={styles.link}>접수 중인 공모전 보기</Link>
      </header>
      <SearchBox key={q} initial={q} onSearch={(next) => setParams(next ? { q: next } : {}, { replace: true })} />
      <p className={styles.total} aria-live="polite">
        {total != null ? <><strong>{total.toLocaleString('ko-KR')}</strong>건</> : ' '}
      </p>

      {query.isPending ? (
        <ul className={styles.list} aria-busy="true" aria-label="공모전을 불러오는 중">
          {Array.from({ length: 6 }, (_, i) => <ContestRowSkeleton key={i} />)}
        </ul>
      ) : query.isError && items.length === 0 ? (
        <ErrorState error={query.error} onRetry={() => query.refetch()} />
      ) : items.length === 0 ? (
        <StateMessage title={q ? '찾는 지난 공모전이 없어요' : '아직 마감된 공모전이 없어요'}>
          {q ? '다른 검색어로 찾아보세요.' : '접수가 끝난 공모전이 여기에 모여요.'}
        </StateMessage>
      ) : (
        <>
          <ul className={styles.list}>
            {items.map((c) => <ContestRow key={c.id} contest={c} currentYear={year} />)}
          </ul>
          {query.hasNextPage && (
            <LoadMore loading={query.isFetchingNextPage} auto={!query.isError} onLoad={() => query.fetchNextPage()} />
          )}
          {query.isError && <ErrorState error={query.error} onRetry={() => query.fetchNextPage()} />}
        </>
      )}
    </div>
  )
}
