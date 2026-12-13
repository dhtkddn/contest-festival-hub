import { useEffect, useRef, useState } from 'react'
import { loadKakaoMaps } from './kakaoMap'
import styles from './NearbyMap.module.css'

export interface MapPoint { id: number; name: string; lat: number; lng: number }

/**
 * 내 위치와 가까운 축제를 실제 지도에 표시한다(FE-06). 지도는 덧붙이는 것이라,
 * 불러오지 못하면 아무것도 그리지 않고 알림 한 줄만 남긴다(목록은 그대로 쓸 수 있다).
 */
export function NearbyMap({ me, points }: { me: { lat: number; lng: number }; points: MapPoint[] }) {
  const ref = useRef<HTMLDivElement>(null)
  const [failed, setFailed] = useState(false)

  useEffect(() => {
    let cancelled = false
    loadKakaoMaps()
      .then((maps) => {
        if (cancelled || !ref.current) return
        const center = new maps.LatLng(me.lat, me.lng)
        const map = new maps.Map(ref.current, { center, level: 7 })
        const bounds = new maps.LatLngBounds()
        bounds.extend(center)
        new maps.Marker({ position: center, title: '내 위치', map })
        for (const p of points) {
          const position = new maps.LatLng(p.lat, p.lng)
          new maps.Marker({ position, title: p.name, map })
          bounds.extend(position)
        }
        if (points.length > 0) map.setBounds(bounds)
      })
      .catch(() => { if (!cancelled) setFailed(true) })
    return () => { cancelled = true }
  }, [me.lat, me.lng, points])

  if (failed) return <p className={styles.fallback}>지도를 불러오지 못해 목록만 보여 드려요.</p>
  return <div ref={ref} className={styles.map} role="img" aria-label="내 위치와 가까운 축제 지도. 같은 내용이 아래 목록에 있어요" />
}
