import { useInfiniteQuery, useQuery } from '@tanstack/react-query'
import { Link } from 'react-router'
import { FestivalCard, FestivalCardSkeleton } from '../entities/festival/FestivalCard'
import { EMPTY_FESTIVAL_FILTERS } from '../entities/festival/period'
import { festivalQueries } from '../entities/festival/queries'
import { useFestivalFilters } from '../entities/festival/useFestivalFilters'
import { PeriodPicker } from '../features/festival-filter/PeriodPicker'
import { useCurrentYear } from '../shared/lib/useCurrentYear'
import { Button } from '../shared/ui/Button'
import { LoadMore } from '../shared/ui/LoadMore'
import { ErrorState, StateMessage } from '../shared/ui/StateMessage'
import styles from './FestivalListPage.module.css'

/** 축제 목록(S06). 전국 지도와 같은 조건(지역, 기간)을 주소로 주고받는다. */
export function FestivalListPage() {
  const { filters, range, today, update, search } = useFestivalFilters()
  const year = useCurrentYear()
  const regions = useQuery(festivalQueries.regions())
  const list = useInfiniteQuery(festivalQueries.list(range, filters.sido, filters.sigungu))
  const items = list.data?.pages.flatMap((p) => p.items) ?? []
  const total = list.data?.pages[0]?.totalCount
  const sigunguOptions = regions.data?.find((r) => r.code === filters.sido)?.sigungu ?? []
  const narrowed = filters.period !== 'all' || filters.sido != null

  return (
    <div className={styles.page}>
      <header className={styles.head}>
        <h1 className={styles.title}>축제 목록</h1>
        <Link to={{ pathname: '/festivals', search }} className={styles.toMap}>지도로 보기</Link>
      </header>

      <div className={styles.filters}>
        <div className={styles.regions}>
          <label>
            <span className="visually-hidden">시도</span>
            <select value={filters.sido ?? ''} onChange={(e) => update({ sido: e.target.value || null })}>
              <option value="">전국</option>
              {regions.data?.map((r) => <option key={r.code} value={r.code}>{r.name}</option>)}
            </select>
          </label>
          <label>
            <span className="visually-hidden">시군구</span>
            <select value={filters.sigungu ?? ''} disabled={filters.sido == null || sigunguOptions.length < 2}
              onChange={(e) => update({ sigungu: e.target.value || null })}>
              <option value="">시군구 전체</option>
              {sigunguOptions.map((g) => <option key={g.code} value={g.code}>{g.name}</option>)}
            </select>
          </label>
        </div>
        <PeriodPicker filters={filters} today={today} update={update} />
      </div>

      <p className={styles.total} aria-live="polite">
        {total != null ? <><strong>{total.toLocaleString('ko-KR')}</strong>개</> : ' '}
      </p>

      {list.isPending ? (
        <ul className={styles.list} aria-busy="true" aria-label="축제를 불러오는 중">
          {Array.from({ length: 6 }, (_, i) => <FestivalCardSkeleton key={i} />)}
        </ul>
      ) : list.isError && items.length === 0 ? (
        <ErrorState subject="축제" error={list.error} onRetry={() => list.refetch()} />
      ) : items.length === 0 ? (
        <StateMessage
          title="이 조건으로 등록된 축제가 없어요"
          action={narrowed && <Button onClick={() => update(EMPTY_FESTIVAL_FILTERS)}>전국, 오늘부터 전부 보기</Button>}
        >
          {narrowed ? '기간을 넓히거나 지역을 바꿔 보세요.' : '새 축제가 등록되면 여기에 보여요.'}
        </StateMessage>
      ) : (
        <>
          <ul className={styles.list}>
            {items.map((f) => <FestivalCard key={f.id} festival={f} currentYear={year} search={search} />)}
          </ul>
          {list.hasNextPage && (
            <LoadMore loading={list.isFetchingNextPage} auto={!list.isError} onLoad={() => list.fetchNextPage()} />
          )}
          {list.isError && <ErrorState subject="축제" error={list.error} onRetry={() => list.fetchNextPage()} />}
        </>
      )}
    </div>
  )
}
