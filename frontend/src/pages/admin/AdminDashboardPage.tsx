import { useQuery } from '@tanstack/react-query'
import { Link } from 'react-router'
import { adminQueries } from '../../entities/admin/api'
import { Skeleton } from '../../shared/ui/Skeleton'
import { ErrorState } from '../../shared/ui/StateMessage'
import styles from './admin.module.css'

const FEEDBACK_LABEL: Record<string, string> = {
  NEW: '새 의견', CHECKED: '확인', PLANNED: '반영 예정', DONE: '반영 완료', REJECTED: '반영 안 함',
}

const EVENT_LABEL: Record<string, string> = {
  LIST_VIEW: '목록 보기',
  FILTER_APPLY: '필터 적용',
  DETAIL_VIEW: '상세 보기',
  SCHEDULE_VIEW: '일정 구역 봄',
  OUTBOUND_CLICK: '신청 링크 누름',
  SCHOOL_LEVEL_PICK: '학교급 고름',
  NOTIFICATION_SETTING: '알림 설정 바꿈',
  LANDING: '들어옴',
}

/** 실제로 센 숫자만 보여 준다. 꾸미거나 어림한 값은 없다. */
export function AdminDashboardPage() {
  const query = useQuery(adminQueries.stats())
  if (query.isPending) return <Skeleton height={240} />
  if (query.isError) return <ErrorState error={query.error} onRetry={() => void query.refetch()} subject="현황을" />
  const s = query.data
  const events = Object.entries(s.usageEvents7d as Record<string, number>)
  const sources = Object.entries(s.landingsBySource7d as Record<string, number>).sort((a, b) => b[1] - a[1])
  const feedback = s.feedbackByStatus as Record<string, number>

  return (
    <div className={styles.stack}>
      <h1 className={styles.title}>현황</h1>
      <section className={styles.panel} aria-labelledby="todo">
        <h2 id="todo" className={styles.heading}>살펴볼 일</h2>
        <dl className={styles.figures}>
          <Figure label="새 의견" value={s.newFeedback} to="/admin/feedback" />
          <Figure label="죽은 링크" value={s.deadLinks} to="/admin/links" />
          <Figure label="최근 7일 알림 실패" value={s.notificationsFailed7d} />
        </dl>
      </section>
      <section className={styles.panel} aria-labelledby="content">
        <h2 id="content" className={styles.heading}>올라와 있는 것</h2>
        <dl className={styles.figures}>
          <Figure label="접수 중·예정 공모전" value={s.openContests} to="/admin/contests" />
          <Figure label="진행 중·예정 축제" value={s.upcomingFestivals} to="/admin/festivals" />
          <Figure label="숨긴 공모전" value={s.hiddenContests} />
          <Figure label="숨긴 축제" value={s.hiddenFestivals} />
        </dl>
      </section>
      <section className={styles.panel} aria-labelledby="people">
        <h2 id="people" className={styles.heading}>쓰는 사람</h2>
        <dl className={styles.figures}>
          <Figure label="회원" value={s.members} />
          <Figure label="이메일 인증한 회원" value={s.verifiedMembers} />
          <Figure label="찜" value={s.bookmarks} />
          <Figure label="최근 7일 보낸 알림" value={s.notificationsSent7d} />
          <Figure label="최근 7일 알림 눌러 들어옴" value={s.notificationClicks7d} />
          <Figure label="최근 7일 방문자" value={s.visitors7d} />
          <Figure label="전체 방문자" value={s.visitorsTotal} />
        </dl>
        <p className={styles.muted}>방문자는 기록을 남긴 브라우저 수예요. 같은 사람이 기기를 바꾸면 둘로 세요.</p>
      </section>
      <section className={styles.panel} aria-labelledby="feedback">
        <h2 id="feedback" className={styles.heading}>의견 처리</h2>
        <dl className={styles.figures}>
          {Object.keys(FEEDBACK_LABEL).map((status) => (
            <Figure key={status} label={FEEDBACK_LABEL[status] ?? status} value={feedback[status] ?? 0} />
          ))}
        </dl>
      </section>
      <section className={styles.panel} aria-labelledby="sources">
        <h2 id="sources" className={styles.heading}>최근 7일 들어온 곳</h2>
        {sources.length === 0 ? (
          <p className={styles.muted}>아직 쌓인 기록이 없어요.</p>
        ) : (
          <dl className={styles.figures}>
            {sources.map(([source, count]) => (
              <Figure key={source} label={source === 'none' ? '표시 없음' : source === 'notify' ? '알림' : source} value={count} />
            ))}
          </dl>
        )}
      </section>
      <section className={styles.panel} aria-labelledby="usage">
        <h2 id="usage" className={styles.heading}>최근 7일 사용 기록</h2>
        {events.length === 0 ? (
          <p className={styles.muted}>아직 쌓인 기록이 없어요.</p>
        ) : (
          <dl className={styles.figures}>
            {events.map(([type, count]) => <Figure key={type} label={EVENT_LABEL[type] ?? type} value={count} />)}
          </dl>
        )}
      </section>
    </div>
  )
}

function Figure({ label, value, to }: { label: string; value: number; to?: string }) {
  return (
    <div className={styles.figure}>
      <dt>{to ? <Link to={to}>{label}</Link> : label}</dt>
      <dd>{value.toLocaleString('ko-KR')}</dd>
    </div>
  )
}
