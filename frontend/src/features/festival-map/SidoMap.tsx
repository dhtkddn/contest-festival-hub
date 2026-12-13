import { useState } from 'react'
import { INSET_BOXES, MAP_SIZE, SIDO_SHAPES, type SidoShape, ULLEUNG } from './sidoShapes.generated'
import type { Tier } from './tiers'
import styles from './SidoMap.module.css'

const DEPTH = 7 // 조각 옆면 두께(px)

/**
 * 시도 16개를 얇은 판을 쌓은 모형처럼 그린다(브리프 9.4). SVG + CSS 변형만 쓴다(3D 엔진 없음).
 * 북쪽 조각부터 그려서 남쪽 조각의 윗면이 북쪽 조각의 옆면을 덮게 하고, 떠오른 조각은 맨 나중에 그린다.
 */
export function SidoMap({ counts, tierOf, onSelect }: {
  counts: Map<string, number>
  tierOf: (count: number) => Tier
  onSelect: (code: string) => void
}) {
  const [hovered, setHovered] = useState<string | null>(null)
  const raisedShape = SIDO_SHAPES.find((s) => s.code === hovered)
  const tier = (s: SidoShape) => tierOf(counts.get(s.code) ?? 0)
  const topProps = (s: SidoShape) => ({
    count: counts.get(s.code) ?? 0,
    tier: tier(s),
    onHover: setHovered,
    onSelect,
  })

  return (
    <div className={styles.stage}>
      <svg viewBox={`0 0 ${MAP_SIZE.width} ${MAP_SIZE.height}`} className={styles.map} role="group" aria-label="시도별 축제 지도">
        <defs>
          <filter id="ground" x="-10%" y="-10%" width="120%" height="130%">
            <feGaussianBlur stdDeviation="10" />
          </filter>
        </defs>

        <Insets />

        {/* 바닥 그림자 하나 */}
        <g className={styles.ground} filter="url(#ground)" aria-hidden="true">
          {SIDO_SHAPES.map((s) => <path key={s.code} d={s.d} transform={`translate(4 ${DEPTH + 10})`} />)}
        </g>

        {/* 옆면을 모두 먼저, 윗면을 그 위에 그린다. 그래야 서울처럼 다른 시도에 둘러싸인 조각도 가려지지 않는다 */}
        <g aria-hidden="true">
          {SIDO_SHAPES.map((s) => (
            <path key={s.code} className={styles.side} data-tier={tier(s)} d={s.d} transform={`translate(0 ${DEPTH})`} />
          ))}
        </g>
        {SIDO_SHAPES.map((s) => <Top key={s.code} shape={s} {...topProps(s)} />)}

        {/* 떠오른 조각은 같은 모양을 맨 위에 한 번 더 그린다(누르는 대상은 그대로 두어 클릭이 끊기지 않게) */}
        {raisedShape && (
          <g key={raisedShape.code} className={styles.raised} aria-hidden="true">
            <path className={styles.side} data-tier={tier(raisedShape)} d={raisedShape.d} transform={`translate(0 ${DEPTH})`} />
            <path className={styles.top} data-tier={tier(raisedShape)} d={raisedShape.d} />
          </g>
        )}

        {/* 울릉도는 상자 안에서 아주 작아 테두리만 진하게 덧그린다 */}
        <path d={ULLEUNG.d} className={styles.islandOutline} aria-hidden="true" />

        <g className={styles.labels} aria-hidden="true">
          {SIDO_SHAPES.map((s) => (
            <Label key={s.code} shape={s} count={counts.get(s.code) ?? 0} onDark={tier(s) >= 3} raised={hovered === s.code} />
          ))}
          <circle cx={ULLEUNG.dokdo[0]} cy={ULLEUNG.dokdo[1]} r={3} className={styles.dokdo} />
          <text x={ULLEUNG.dokdo[0]} y={ULLEUNG.dokdo[1] + 20} className={styles.islandName} textAnchor="middle">독도</text>
        </g>

        {/* 좁은 지역은 조각을 누르기 어려워 밖으로 뺀 이름표도 누를 수 있게 한다(낭독기에는 조각 쪽 버튼만 읽힌다) */}
        <g aria-hidden="true">
          {SIDO_SHAPES.filter((s) => s.leader).map((s) => (
            <rect key={s.code} className={styles.labelHit} x={s.label[0] - 34} y={s.label[1] - 24} width={68} height={52} rx={8}
              onMouseEnter={() => setHovered(s.code)} onMouseLeave={() => setHovered(null)} onClick={() => onSelect(s.code)} />
          ))}
        </g>
      </svg>
    </div>
  )
}

function Top({ shape, count, tier, onHover, onSelect }: {
  shape: SidoShape
  count: number
  tier: Tier
  onHover: (code: string | null) => void
  onSelect: (code: string) => void
}) {
  return (
    <path
      className={styles.top}
      data-tier={tier}
      d={shape.code === '47' ? `${shape.d}${ULLEUNG.d}` : shape.d}
      role="button"
      tabIndex={0}
      aria-label={`${shape.name}, 축제 ${count}건`}
      onMouseEnter={() => onHover(shape.code)}
      onMouseLeave={() => onHover(null)}
      onFocus={() => onHover(shape.code)}
      onBlur={() => onHover(null)}
      onClick={() => onSelect(shape.code)}
      onKeyDown={(e) => {
        if (e.key === 'Enter' || e.key === ' ') { e.preventDefault(); onSelect(shape.code) }
      }}
    />
  )
}

function Label({ shape, count, onDark, raised }: { shape: SidoShape; count: number; onDark: boolean; raised: boolean }) {
  const [x, y] = shape.label
  const lift = raised ? -6 : 0
  return (
    <g className={styles.label} data-on-dark={(!shape.leader && onDark) || undefined} transform={`translate(0 ${lift})`}>
      {shape.leader && <line x1={shape.anchor[0]} y1={shape.anchor[1]} x2={x} y2={y - 4} className={styles.leader} />}
      <text x={x} y={y - 2} className={styles.name}>{shape.name}</text>
      <text x={x} y={y + 19} className={styles.count}>{count}</text>
    </g>
  )
}

/** 제주와 울릉도·독도를 실제 위치에서 옮겨 그렸다는 표시 상자 */
function Insets() {
  const { jeju, islands } = INSET_BOXES
  return (
    <g className={styles.inset} aria-hidden="true">
      <rect x={jeju.x} y={jeju.y} width={jeju.w} height={jeju.h} rx={6} />
      <rect x={islands.x} y={islands.y} width={islands.w} height={islands.h} rx={6} />
      <text x={islands.x + 8} y={islands.y + 18} className={styles.islandName}>울릉도</text>
    </g>
  )
}
