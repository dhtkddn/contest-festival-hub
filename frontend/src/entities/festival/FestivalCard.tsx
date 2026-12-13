import { Link, useLocation } from 'react-router'
import type { Schemas } from '../../shared/api/client'
import { Skeleton } from '../../shared/ui/Skeleton'
import row from '../contest/ContestRow.module.css'
import { festivalBadge, festivalTone, formatFestivalDates, formatRegion } from './labels'

type Summary = Pick<Schemas['FestivalSummary'],
  'id' | 'name' | 'sidoName' | 'sigunguName' | 'place' | 'startDate' | 'endDate' | 'status' | 'daysUntilStart' | 'isSample'>

/** 축제 카드. 공모전 카드와 같은 틀(왼쪽 표 + 내용)을 쓴다. */
export function FestivalCard({ festival, currentYear, distanceKm, search = '' }: {
  festival: Summary
  currentYear: number
  distanceKm?: number
  /** 상세에서 돌아올 때 조건이 이어지도록 붙이는 주소 꼬리 */
  search?: string
}) {
  const { pathname } = useLocation()
  const badge = festivalBadge(festival.status, festival.daysUntilStart)
  return (
    <li className={row.row}>
      <Link to={`/festivals/${festival.id}`} state={{ from: search, path: pathname }} className={row.link}>
        <div className={`${row.deadline} ${row[festivalTone(festival.status)]}`}>
          <span className={`${row.dday} ${badge.startsWith('D-') ? '' : row.word}`}>{badge}</span>
          {distanceKm != null && <span className={row.date}>{distanceKm < 1 ? '1km 안' : `${distanceKm.toFixed(1)}km`}</span>}
        </div>
        <div className={row.body}>
          <p className={row.title}>
            {festival.name}
            {festival.isSample && !festival.name.startsWith('[견본]') && <span className={row.sample}>견본</span>}
          </p>
          <p className={row.facts}>{formatFestivalDates(festival.startDate, festival.endDate, currentYear)}</p>
          <p className={row.host}>
            {formatRegion(festival.sidoName, festival.sigunguName)}
            {festival.place && ` · ${festival.place}`}
          </p>
        </div>
      </Link>
    </li>
  )
}

export function FestivalCardSkeleton() {
  return (
    <li className={row.row} aria-hidden="true">
      <div className={row.link}>
        <div className={row.deadline}><Skeleton width={56} height={44} /></div>
        <div className={row.body}>
          <Skeleton width="70%" height={18} />
          <Skeleton width="50%" height={14} />
          <Skeleton width="40%" height={14} />
        </div>
      </div>
    </li>
  )
}
