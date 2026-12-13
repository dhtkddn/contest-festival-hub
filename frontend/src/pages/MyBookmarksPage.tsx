import { useQuery } from '@tanstack/react-query'
import { Link, useSearchParams } from 'react-router'
import { ContestRow, ContestRowSkeleton } from '../entities/contest/ContestRow'
import { FestivalCard, FestivalCardSkeleton } from '../entities/festival/FestivalCard'
import { meQueries } from '../entities/member/api'
import { RequireMember } from '../features/auth/RequireMember'
import { useCurrentYear } from '../shared/lib/useCurrentYear'
import { ErrorState, StateMessage } from '../shared/ui/StateMessage'
import styles from './MyPages.module.css'

export function MyBookmarksPage() {
  return (
    <div className={styles.page}>
      <h1 className={styles.title}>찜 목록</h1>
      <RequireMember what="찜 목록을 보려면">
        <Bookmarks />
      </RequireMember>
    </div>
  )
}

/** 공모전·축제 탭. 고른 탭은 주소에 담는다. 마감되거나 끝난 것도 그대로 보여 준다(직접 지울 때까지). */
function Bookmarks() {
  const [params, setParams] = useSearchParams()
  const tab = params.get('tab') === 'festivals' ? 'festivals' : 'contests'
  const year = useCurrentYear()
  const contests = useQuery({ ...meQueries.contestBookmarks(), enabled: tab === 'contests' })
  const festivals = useQuery({ ...meQueries.festivalBookmarks(), enabled: tab === 'festivals' })
  const query = tab === 'contests' ? contests : festivals
  const count = query.data?.items.length

  return (
    <>
      <div className={styles.tabs} role="tablist" aria-label="찜 종류">
        <button type="button" role="tab" aria-selected={tab === 'contests'} className={styles.tab}
          onClick={() => setParams({}, { replace: true })}>공모전</button>
        <button type="button" role="tab" aria-selected={tab === 'festivals'} className={styles.tab}
          onClick={() => setParams({ tab: 'festivals' }, { replace: true })}>축제</button>
      </div>
      <div role="tabpanel" aria-label={tab === 'contests' ? '찜한 공모전' : '찜한 축제'}>
        {query.isPending ? (
          <ul className={styles.list} aria-busy="true">
            {Array.from({ length: 3 }, (_, i) => tab === 'contests' ? <ContestRowSkeleton key={i} /> : <FestivalCardSkeleton key={i} />)}
          </ul>
        ) : query.isError ? (
          <ErrorState error={query.error} onRetry={() => query.refetch()} subject="찜 목록을" />
        ) : count === 0 ? (
          <StateMessage
            title={tab === 'contests' ? '찜한 공모전이 아직 없어요' : '찜한 축제가 아직 없어요'}
            action={<Link to={tab === 'contests' ? '/contests' : '/festivals'} className={styles.more}>{tab === 'contests' ? '공모전 보러 가기' : '축제 보러 가기'}</Link>}
          >
            상세 화면에서 찜하기를 누르면 여기에 모여요.
          </StateMessage>
        ) : (
          <>
            <p className={styles.total}>찜 <strong>{count}</strong>건</p>
            <ul className={styles.list}>
              {tab === 'contests'
                ? contests.data?.items.map((c) => <ContestRow key={c.id} contest={c} currentYear={year} />)
                : festivals.data?.items.map((f) => <FestivalCard key={f.id} festival={f} currentYear={year} />)}
            </ul>
          </>
        )}
      </div>
    </>
  )
}
