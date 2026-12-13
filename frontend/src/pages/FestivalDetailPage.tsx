import { useQuery } from '@tanstack/react-query'
import { Link, useLocation, useParams } from 'react-router'
import { formatDate, UNKNOWN } from '../entities/contest/labels'
import {
  FESTIVAL_LINK_LABEL, FESTIVAL_SOURCE_LABEL, festivalBadge, festivalTone, formatFestivalDates, formatRegion,
} from '../entities/festival/labels'
import { festivalQueries } from '../entities/festival/queries'
import type { Schemas } from '../shared/api/client'
import { ApiError } from '../shared/api/client'
import { useCurrentYear } from '../shared/lib/useCurrentYear'
import { BookmarkButton } from '../features/bookmark/BookmarkButton'
import { ExternalButton } from '../shared/ui/Button'
import { Skeleton } from '../shared/ui/Skeleton'
import { ErrorState, StateMessage } from '../shared/ui/StateMessage'
import styles from './ContestDetailPage.module.css'

type Detail = Schemas['FestivalDetail']

const STATUS_LABEL: Record<Detail['status'], string> = { ONGOING: '진행 중', UPCOMING: '예정', ENDED: '끝난 축제' }

/** 축제 상세(S07). 공모전 상세와 같은 틀을 쓴다. 모르는 값은 지어내지 않고 "주최 측 공지를 확인하세요"로 보여 준다. */
export function FestivalDetailPage() {
  const id = Number(useParams().id)
  const valid = Number.isInteger(id) && id > 0
  const query = useQuery({ ...festivalQueries.detail(id), enabled: valid })

  if (!valid || (query.error instanceof ApiError && query.error.status === 404)) {
    return (
      <StateMessage title="축제를 찾을 수 없어요" action={<Link to="/festivals" className={styles.back}>축제 지도로 가기</Link>}>
        주소가 바뀌었거나 내려간 축제예요.
      </StateMessage>
    )
  }
  if (query.isError) return <ErrorState subject="축제" error={query.error} onRetry={() => query.refetch()} />
  if (query.isPending) {
    return (
      <div className={styles.page} aria-busy="true" aria-label="축제를 불러오는 중">
        <div className={styles.head}>
          <Skeleton width={96} height={20} />
          <Skeleton width="90%" height={28} />
          <Skeleton width="50%" height={16} />
        </div>
      </div>
    )
  }
  return <DetailView f={query.data} />
}

/** 들어온 화면으로 돌아가는 링크. 주소를 직접 열었으면 지도로 간다. */
const BACK_LINKS: Record<string, { path: string; label: string }> = {
  '/festivals': { path: '/festivals', label: '축제 지도로 돌아가기' },
  '/festivals/list': { path: '/festivals/list', label: '축제 목록으로 돌아가기' },
  '/festivals/nearby': { path: '/festivals/nearby', label: '내 주변 축제로 돌아가기' },
}

function DetailView({ f }: { f: Detail }) {
  const year = useCurrentYear()
  // 목록·지도에서 들어왔으면 그 조건으로 돌아간다
  const state = useLocation().state as { from?: string; path?: string } | null
  const back = BACK_LINKS[state?.path ?? ''] ?? BACK_LINKS['/festivals']
  const primary = f.links.find((l) => l.primary) ?? f.links[0]
  const others = f.links.filter((l) => l !== primary)
  const address = f.roadAddress ?? f.jibunAddress
  const badge = festivalBadge(f.status, f.daysUntilStart)

  return (
    <article className={styles.page}>
      <header className={styles.head}>
        <p className={`${styles.status} ${styles[festivalTone(f.status)]}`}>
          <span>{STATUS_LABEL[f.status]}</span>
          {f.status === 'UPCOMING' && <strong>{badge}</strong>}
          {f.isSample && <span className={styles.sample}>견본 데이터</span>}
        </p>
        <h1 className={styles.title}>{f.name}</h1>
        <p className={styles.host}>{formatRegion(f.sidoName, f.sigunguName)}</p>
        <div className={styles.bookmark}><BookmarkButton type="festivals" id={f.id} /></div>
      </header>

      <section className={styles.section} aria-labelledby="period">
        <h2 id="period" className={styles.h2}>기간</h2>
        <p className={styles.period}><strong>{formatFestivalDates(f.startDate, f.endDate, year)}</strong></p>
      </section>

      <section className={styles.section} aria-labelledby="where">
        <h2 id="where" className={styles.h2}>장소</h2>
        <dl className={styles.facts}>
          <Fact term="장소" value={f.place} />
          <Fact term="주소" value={address} />
        </dl>
      </section>

      <section className={styles.section} aria-labelledby="visit">
        <h2 id="visit" className={styles.h2}>이용 안내</h2>
        <dl className={styles.facts}>
          <Fact term="운영 시간" value={f.openingHours} />
          <Fact term="입장료" value={f.fee} />
          <Fact term="문의" value={f.contact} />
          <Fact term="주최" value={f.organizer} optional />
          <Fact term="참고" value={f.note} optional />
        </dl>
        {others.length > 0 && (
          <ul className={styles.links}>
            {others.map((l) => (
              <li key={l.url}><a href={l.url} target="_blank" rel="noopener noreferrer">{FESTIVAL_LINK_LABEL[l.kind]}</a></li>
            ))}
          </ul>
        )}
      </section>

      <footer className={styles.source}>
        <p>
          출처 {f.sourceUrl
            ? <a href={f.sourceUrl} target="_blank" rel="noopener noreferrer">{FESTIVAL_SOURCE_LABEL[f.source] ?? '출처 보기'}</a>
            : FESTIVAL_SOURCE_LABEL[f.source] ?? '운영자 등록'}
          {f.lastVerifiedOn && `, ${formatDate(f.lastVerifiedOn, year)} 기준`}
        </p>
        <p>날짜와 장소가 바뀌었을 수 있어요. 가기 전에 공식 안내를 꼭 확인하세요.</p>
        <p><Link to={{ pathname: back.path, search: state?.from ?? '' }} className={styles.back}>{back.label}</Link></p>
      </footer>

      <div className={styles.cta}>
        {primary ? (
          <ExternalButton href={primary.url} block variant={f.status === 'ENDED' ? 'secondary' : 'primary'}>
            {FESTIVAL_LINK_LABEL[primary.kind]} 보기
          </ExternalButton>
        ) : (
          <p className={styles.unknown}>공식 페이지 주소가 등록되지 않았어요.</p>
        )}
      </div>
    </article>
  )
}

function Fact({ term, value, optional }: { term: string; value: string | null; optional?: boolean }) {
  if (value == null && optional) return null
  return (
    <>
      <dt>{term}</dt>
      <dd className={value == null ? styles.unknown : undefined}>{value ?? UNKNOWN}</dd>
    </>
  )
}
