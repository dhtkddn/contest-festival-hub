import { Link } from 'react-router'
import type { Schemas } from '../../shared/api/client'
import { Skeleton } from '../../shared/ui/Skeleton'
import { dDayLabel } from './contestPeriod'
import { deadlineTone } from './tone'
import { formatAge, formatDate, formatPrize, formatTargets, formatTime, PARTICIPATION_LABEL } from './labels'
import styles from './ContestRow.module.css'

type Summary = Schemas['ContestSummary']

export function ContestRow({ contest, currentYear }: { contest: Summary; currentYear: number }) {
  const tone = deadlineTone(contest.status, contest.dDay)
  const label = dDayLabel(contest.status, contest.dDay)
  const targets = formatTargets(contest.targets)
  const participation = contest.participation.map((p) => PARTICIPATION_LABEL[p]).join('·')
  const restrictions = [
    contest.regionRestrictionText,
    formatAge(contest.ageMin, contest.ageMax),
    contest.affiliationText,
  ].filter(Boolean)

  return (
    <li className={styles.row}>
      <Link to={`/contests/${contest.id}`} className={styles.link}>
        <div className={`${styles.deadline} ${styles[tone]}`}>
          <span className={`${styles.dday} ${label.startsWith('D-') ? '' : styles.word}`}>{label}</span>
          <span className={styles.date}>
            {contest.status === 'UPCOMING' && contest.applyStart
              ? `${formatDate(contest.applyStart.slice(0, 10), currentYear)} 시작`
              : `${formatDate(contest.applyEndDate, currentYear)}${contest.applyEndTime ? ` ${formatTime(contest.applyEndTime)}` : ''}`}
          </span>
        </div>
        <div className={styles.body}>
          <p className={styles.title}>
            {contest.title}
            {contest.isSample && !contest.title.startsWith('[견본]') && <span className={styles.sample}>견본</span>}
          </p>
          <p className={styles.host}>{contest.hostName}</p>
          <p className={styles.facts}>
            {targets && <span>{targets}</span>}
            {participation && <span>{participation}</span>}
            {contest.firstCome && <span>선착순</span>}
            {contest.totalPrizeKrw != null && <span className={styles.prize}>상금 {formatPrize(contest.totalPrizeKrw)}</span>}
          </p>
          {restrictions.length > 0 && <p className={styles.limit}><strong>제한</strong>{restrictions.join(', ')}</p>}
        </div>
      </Link>
    </li>
  )
}

export function ContestRowSkeleton() {
  return (
    <li className={`${styles.row} ${styles.skeletonRow}`} aria-hidden="true">
      <div className={styles.link}>
        <div className={styles.deadline}>
          <Skeleton width={44} height={20} />
          <Skeleton width={56} height={12} />
        </div>
        <div className={styles.body}>
          <Skeleton width="80%" height={18} />
          <Skeleton width="40%" height={14} />
          <Skeleton width="60%" height={14} />
        </div>
      </div>
    </li>
  )
}
