import type { CSSProperties } from 'react'
import { SidoMap } from './SidoMap'
import { MAP_SIZE, SIDO_SHAPES } from './sidoShapes.generated'
import { SigunguMap } from './SigunguMap'
import type { Tier } from './tiers'
import styles from './FestivalMap.module.css'

/**
 * 전국 지도와 시도 확대 화면을 한 무대에 겹쳐 둔다(브리프 9.4).
 * 시도를 누르면 전국 지도는 흐려지며 물러나고, 고른 시도가 그 자리에서 앞으로 커지며 시군구로 나뉜다(350ms).
 * 지도 바깥(무대 빈 곳)을 누르면 전국으로 돌아간다. 뒤로 가기는 주소가 바뀌므로 저절로 된다.
 */
export function FestivalMap({ sido, sigungu, sidoCounts, sigunguCounts, sidoTier, sigunguTier, onSelectSido, onSelectSigungu, onBack }: {
  sido: string | null
  sigungu: string | null
  sidoCounts: Map<string, number>
  sigunguCounts: Map<string, number>
  sidoTier: (count: number) => Tier
  sigunguTier: (count: number) => Tier
  onSelectSido: (code: string) => void
  onSelectSigungu: (code: string | null) => void
  onBack: () => void
}) {
  const shape = SIDO_SHAPES.find((s) => s.code === sido)
  // 확대가 시작되는 자리: 전국 지도에서 그 시도가 있던 곳
  const origin = shape
    ? ({ '--ox': `${(shape.anchor[0] / MAP_SIZE.width) * 100}%`, '--oy': `${(shape.anchor[1] / MAP_SIZE.height) * 100}%` } as CSSProperties)
    : undefined

  return (
    <div className={styles.stage} data-zoomed={shape ? '' : undefined} onClick={shape ? onBack : undefined}>
      <div className={styles.national} inert={shape ? true : undefined}>
        <SidoMap counts={sidoCounts} tierOf={sidoTier} onSelect={onSelectSido} />
      </div>
      {shape && (
        <div key={shape.code} className={styles.detail} style={origin}>
          <SigunguMap sido={shape.code} sidoName={shape.name} counts={sigunguCounts} tierOf={sigunguTier}
            selected={sigungu} onSelect={onSelectSigungu} />
        </div>
      )}
    </div>
  )
}
