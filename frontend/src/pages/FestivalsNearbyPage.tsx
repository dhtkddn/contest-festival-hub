import { useQuery } from '@tanstack/react-query'
import { useMemo, useState } from 'react'
import { Link } from 'react-router'
import { FestivalCard, FestivalCardSkeleton } from '../entities/festival/FestivalCard'
import { festivalQueries } from '../entities/festival/queries'
import { NearbyMap } from '../features/festival-nearby/NearbyMap'
import { useCurrentYear } from '../shared/lib/useCurrentYear'
import { Button } from '../shared/ui/Button'
import { ToggleChip } from '../shared/ui/Chip'
import { ErrorState, StateMessage } from '../shared/ui/StateMessage'
import styles from './FestivalsNearbyPage.module.css'

type Position = { lat: number; lng: number }
type Locate =
  | { step: 'idle' }
  | { step: 'asking' }
  | { step: 'ready'; position: Position }
  | { step: 'denied' }
  | { step: 'failed' }

const RADIUS_KM = [5, 20, 50] as const

/**
 * 내 주변 축제(S08). 위치는 버튼을 눌렀을 때만 묻고, 이 화면에서 서버에 한 번 보내 가까운 축제를 받는 데만 쓴다.
 * 저장하지 않으며(기기에도, 서버에도) 거절해도 전국 지도로 찾을 수 있다.
 */
export function FestivalsNearbyPage() {
  const [locate, setLocate] = useState<Locate>({ step: 'idle' })
  const [radius, setRadius] = useState<number>(20)

  const ask = () => {
    if (!('geolocation' in navigator)) return setLocate({ step: 'failed' })
    setLocate({ step: 'asking' })
    navigator.geolocation.getCurrentPosition(
      (p) => setLocate({ step: 'ready', position: { lat: p.coords.latitude, lng: p.coords.longitude } }),
      (e) => setLocate({ step: e.code === e.PERMISSION_DENIED ? 'denied' : 'failed' }),
      { enableHighAccuracy: false, timeout: 10_000, maximumAge: 5 * 60_000 },
    )
  }

  return (
    <div className={styles.page}>
      <h1 className={styles.title}>내 주변 축제</h1>

      {locate.step === 'ready' ? (
        <Results position={locate.position} radius={radius} onRadius={setRadius} />
      ) : locate.step === 'denied' ? (
        <StateMessage title="위치를 쓸 수 없어요" action={<Link to="/festivals" className={styles.link}>전국 지도에서 찾기</Link>}>
          위치 없이도 전국 지도에서 지역을 골라 찾을 수 있어요. 위치를 쓰려면 브라우저나 기기 설정에서 위치 권한을 허용해 주세요.
        </StateMessage>
      ) : locate.step === 'failed' ? (
        <StateMessage title="지금 위치를 알 수 없어요" action={<Button onClick={ask}>다시 시도</Button>}>
          잠시 후 다시 시도하거나 <Link to="/festivals">전국 지도</Link>에서 지역을 골라 주세요.
        </StateMessage>
      ) : (
        <div className={styles.intro}>
          <p>지금 있는 곳에서 가까운 축제를 거리순으로 보여 드려요.</p>
          <p className={styles.small}>위치는 가까운 축제를 찾는 데 한 번만 쓰고 저장하지 않아요.</p>
          <Button variant="primary" onClick={ask} disabled={locate.step === 'asking'}>
            {locate.step === 'asking' ? '위치를 확인하는 중이에요' : '내 위치로 찾기'}
          </Button>
          <Link to="/festivals" className={styles.link}>위치 없이 전국 지도에서 찾기</Link>
        </div>
      )}
    </div>
  )
}

function Results({ position, radius, onRadius }: { position: Position; radius: number; onRadius: (km: number) => void }) {
  const year = useCurrentYear()
  const query = useQuery(festivalQueries.nearby(position.lat, position.lng, radius))
  const items = query.data?.items
  const points = useMemo(
    () => (items ?? []).map((f) => ({ id: f.id, name: f.name, lat: f.latitude, lng: f.longitude })),
    [items],
  )

  return (
    <>
      <div className={styles.radius} role="group" aria-label="찾을 거리">
        {RADIUS_KM.map((km) => (
          <ToggleChip key={km} label={`${km}km 안`} selected={radius === km} onToggle={() => onRadius(km)} />
        ))}
      </div>

      {query.isPending ? (
        <ul className={styles.list} aria-busy="true" aria-label="가까운 축제를 찾는 중">
          {Array.from({ length: 3 }, (_, i) => <FestivalCardSkeleton key={i} />)}
        </ul>
      ) : query.isError ? (
        <ErrorState subject="축제" error={query.error} onRetry={() => query.refetch()} />
      ) : items!.length === 0 ? (
        <StateMessage title={`${radius}km 안에 열리는 축제가 없어요`}
          action={radius < 50 ? <Button onClick={() => onRadius(50)}>50km까지 넓혀 보기</Button> : <Link to="/festivals" className={styles.link}>전국 지도에서 찾기</Link>}>
          위치 정보가 등록된 축제만 여기에 나와요. 전국 지도에는 더 많은 축제가 있어요.
        </StateMessage>
      ) : (
        <>
          <NearbyMap me={position} points={points} />
          <p className={styles.total} aria-live="polite"><strong>{items!.length}</strong>개, 가까운 순</p>
          <ul className={styles.list}>
            {items!.map((f) => <FestivalCard key={f.id} festival={f} currentYear={year} distanceKm={f.distanceKm} />)}
          </ul>
        </>
      )}
    </>
  )
}
