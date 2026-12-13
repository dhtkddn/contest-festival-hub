import { useQuery } from '@tanstack/react-query'
import { Link, useParams } from 'react-router'
import type { Schemas } from '../shared/api/client'
import { ApiError } from '../shared/api/client'
import { deadlineTone } from '../entities/contest/tone'
import { useCurrentYear } from '../shared/lib/useCurrentYear'
import { dDayLabel } from '../entities/contest/contestPeriod'
import {
  formatAge, formatDate, formatPrize, formatTargets, formatTime, HOST_TYPE_LABEL,
  PARTICIPATION_LABEL, PROGRESS_MODE_LABEL, UNKNOWN,
} from '../entities/contest/labels'
import { contestQueries } from '../entities/contest/queries'
import { BookmarkButton } from '../features/bookmark/BookmarkButton'
import { ExternalButton } from '../shared/ui/Button'
import { track } from '../shared/analytics/track'
import { useSeen } from '../shared/analytics/useSeen'
import { Skeleton } from '../shared/ui/Skeleton'
import { ErrorState, StateMessage } from '../shared/ui/StateMessage'
import styles from './ContestDetailPage.module.css'

type Detail = Schemas['ContestDetail']

const LINK_LABEL: Record<Schemas['Link']['kind'], string> = {
  OFFICIAL_APPLY: '신청하러 가기',
  OFFICIAL_NOTICE: '공식 공고 보기',
  OFFICIAL_HOME: '주최 측 안내 페이지',
  AGGREGATOR: '모음 사이트에서 보기',
  PRESS: '보도 자료 보기',
  OTHER: '관련 페이지 보기',
}

const STATUS_LABEL: Record<Detail['status'], string> = { OPEN: '접수 중', UPCOMING: '접수 예정', CLOSED: '마감' }

export function ContestDetailPage() {
  const id = Number(useParams().id)
  const valid = Number.isInteger(id) && id > 0
  const query = useQuery({ ...contestQueries.detail(id), enabled: valid })

  if (!valid || (query.error instanceof ApiError && query.error.status === 404)) {
    return (
      <StateMessage title="공모전을 찾을 수 없어요" action={<Link to="/contests" className={styles.back}>공모전 목록으로 가기</Link>}>
        주소가 바뀌었거나 내려간 공고예요.
      </StateMessage>
    )
  }
  if (query.isError) return <ErrorState error={query.error} onRetry={() => query.refetch()} />
  if (query.isPending) return <DetailSkeleton />
  return <DetailView c={query.data} />
}

function DetailView({ c }: { c: Detail }) {
  const scheduleRef = useSeen<HTMLElement>(() => track('SCHEDULE_VIEW', { kind: 'contests' }))
  const year = useCurrentYear()
  const tone = deadlineTone(c.status, c.dDay)
  const primary = c.links.find((l) => l.primary) ?? c.links[0]
  const others = c.links.filter((l) => l !== primary)
  const team = formatTeam(c.teamMin, c.teamMax)

  return (
    <article className={styles.page}>
      <header className={styles.head}>
        <p className={`${styles.status} ${styles[tone]}`}>
          <span>{STATUS_LABEL[c.status]}</span>
          {c.status !== 'CLOSED' && <strong>{dDayLabel(c.status, c.dDay)}</strong>}
          {c.firstCome && <span>선착순</span>}
          {c.isSample && <span className={styles.sample}>견본 데이터</span>}
        </p>
        <h1 className={styles.title}>{c.title}</h1>
        <p className={styles.host}>
          {c.hostName}
          {c.hostTypes.length > 0 && ` (${c.hostTypes.map((h) => HOST_TYPE_LABEL[h]).join(', ')})`}
        </p>
        <div className={styles.bookmark}><BookmarkButton type="contests" id={c.id} /></div>
      </header>

      <section className={styles.section} aria-labelledby="period">
        <h2 id="period" className={styles.h2}>접수 기간</h2>
        <p className={styles.period}>
          {c.applyStart ? formatDate(c.applyStart.slice(0, 10), year) : '등록 때부터'}
          {' ~ '}
          <strong>
            {formatDate(c.applyEndDate, year)} {c.applyEndTime ? formatTime(c.applyEndTime) : '23:59'}
          </strong>
        </p>
      </section>

      <section className={styles.section} aria-labelledby="who">
        <h2 id="who" className={styles.h2}>참가 대상과 자격</h2>
        <dl className={styles.facts}>
          <Fact term="대상" value={formatTargets(c.targets)} />
          <Fact term="참가 형태" value={c.participation.map((p) => PARTICIPATION_LABEL[p]).join(', ') || null} />
          <Fact term="팀 인원" value={team} optional />
          <Fact term="나이" value={formatAge(c.ageMin, c.ageMax)} optional />
          <Fact term="사는 지역" value={c.regionRestrictionText} />
          <Fact term="소속" value={c.affiliationText} optional />
          <Fact term="진행 방식" value={c.progressMode ? PROGRESS_MODE_LABEL[c.progressMode] : null} />
        </dl>
        {c.eligibilityRaw && <p className={styles.raw}>{c.eligibilityRaw}</p>}
      </section>

      <section ref={scheduleRef} className={styles.section} aria-labelledby="schedule">
        <h2 id="schedule" className={styles.h2}>일정</h2>
        {c.schedules.length === 0 ? (
          <p className={styles.unknown}>{UNKNOWN}</p>
        ) : (
          <ol className={styles.timeline}>
            {c.schedules.map((s, i) => (
              <li key={i}>
                <span className={styles.when}>
                  {s.startDate ? formatDate(s.startDate, year) : '날짜 미정'}
                  {s.endDate && s.endDate !== s.startDate && ` ~ ${formatDate(s.endDate, year)}`}
                  {s.atTime && ` ${formatTime(s.atTime)}`}
                </span>
                <span className={styles.what}>{s.label}</span>
                {(s.place || s.methodText) && <span className={styles.where}>{[s.place, s.methodText].filter(Boolean).join(', ')}</span>}
              </li>
            ))}
          </ol>
        )}
      </section>

      <section className={styles.section} aria-labelledby="prize">
        <h2 id="prize" className={styles.h2}>상금과 혜택</h2>
        <dl className={styles.facts}>
          <Fact term="총상금" value={c.totalPrizeKrw != null ? formatPrize(c.totalPrizeKrw) : null} />
          <Fact term="혜택" value={c.benefits} optional />
        </dl>
      </section>

      <section className={styles.section} aria-labelledby="how">
        <h2 id="how" className={styles.h2}>접수 방법</h2>
        <p>{c.applyMethod ?? <span className={styles.unknown}>{UNKNOWN}</span>}</p>
        {c.entryFee && <p className={styles.note}>참가비 {c.entryFee}</p>}
        {others.length > 0 && (
          <ul className={styles.links}>
            {others.map((l) => (
              <li key={l.url}><a href={l.url} target="_blank" rel="noopener noreferrer">{LINK_LABEL[l.kind]}</a></li>
            ))}
          </ul>
        )}
      </section>

      <footer className={styles.source}>
        <p>
          출처 {c.sourceUrl ? <a href={c.sourceUrl} target="_blank" rel="noopener noreferrer">주최 측 공지</a> : '주최 측 공지'}
          {c.lastVerifiedOn && `, ${formatDate(c.lastVerifiedOn, year)}에 마지막으로 확인했어요`}
        </p>
        <p>내용이 바뀌었을 수 있어요. 신청 전에 주최 측 공지를 꼭 확인하세요.</p>
      </footer>

      <div className={styles.cta}>
        {primary && c.status !== 'CLOSED' ? (
          <ExternalButton href={primary.url} block>{LINK_LABEL[primary.kind]}</ExternalButton>
        ) : primary ? (
          <ExternalButton href={primary.url} block variant="secondary">지난 공고 보기</ExternalButton>
        ) : (
          <p className={styles.unknown}>신청 링크가 없어요. {UNKNOWN}</p>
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

function formatTeam(min: number | null, max: number | null): string | null {
  if (min != null && max != null) return min === max ? `${min}명` : `${min}~${max}명`
  if (min != null) return `${min}명 이상`
  if (max != null) return `최대 ${max}명`
  return null
}

function DetailSkeleton() {
  return (
    <div className={styles.page} aria-busy="true" aria-label="공모전을 불러오는 중">
      <div className={styles.head}>
        <Skeleton width={96} height={20} />
        <Skeleton width="90%" height={28} />
        <Skeleton width="50%" height={16} />
      </div>
      {[0, 1, 2].map((i) => (
        <div key={i} className={styles.section}>
          <Skeleton width={80} height={18} />
          <Skeleton height={14} />
          <Skeleton width="70%" height={14} />
        </div>
      ))}
    </div>
  )
}
