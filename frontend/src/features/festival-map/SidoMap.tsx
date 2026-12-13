import { useState } from 'react'
import { INSET_BOXES, MAP_SIZE, SIDO_SHAPES, type SidoShape, ULLEUNG } from './sidoShapes.generated'
import { tierOf } from './tiers'
import styles from './SidoMap.module.css'

const DEPTH = 7 // 조각 옆면 두께(px)

/**
 * 시도 17개를 얇은 판을 쌓은 모형처럼 그린다(브리프 9.4). SVG + CSS 변형만 쓴다(3D 엔진 없음).
 * 북쪽 조각부터 그려서 남쪽 조각의 윗면이 북쪽 조각의 옆면을 덮게 하고, 떠오른 조각은 맨 나중에 그린다.
 */
export function SidoMap({ counts, selected, onSelect }: {
  counts: Map<string, number>
  selected: string | null
  onSelect: (code: string | null) => void
}) {
  const [hovered, setHovered] = useState<string | null>(null)
  const raised = selected ?? hovered
  const raisedShape = SIDO_SHAPES.find((s) => s.code === raised)
  const tier = (s: SidoShape) => tierOf(counts.get(s.code) ?? 0)
  const dim = (s: SidoShape) => (selected != null && selected !== s.code) || undefined
  const topProps = (s: SidoShape) => ({
    count: counts.get(s.code) ?? 0,
    selected: selected === s.code,
    dimmed: dim(s),
    onHover: setHovered,
    onSelect,
  })

  return (
    <div className={styles.stage} data-selected={selected ?? undefined}>
      <svg
        viewBox={`0 0 ${MAP_SIZE.width} ${MAP_SIZE.height}`}
        className={styles.map}
        role="group"
        aria-label="시도별 축제 지도"
        onClick={() => onSelect(null)}
      >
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
            <path key={s.code} className={styles.side} data-tier={tier(s)} data-dimmed={dim(s)} d={s.d} transform={`translate(0 ${DEPTH})`} />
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
          {SIDO_SHAPES.map((s) => <Label key={s.code} shape={s} count={counts.get(s.code) ?? 0} raised={raised === s.code} />)}
          <circle cx={ULLEUNG.dokdo[0]} cy={ULLEUNG.dokdo[1]} r={3} className={styles.dokdo} />
          <text x={ULLEUNG.dokdo[0]} y={ULLEUNG.dokdo[1] + 20} className={styles.islandName} textAnchor="middle">독도</text>
        </g>
      </svg>
    </div>
  )
}

function Top({ shape, count, selected, dimmed, onHover, onSelect }: {
  shape: SidoShape
  count: number
  selected: boolean
  dimmed: true | undefined
  onHover: (code: string | null) => void
  onSelect: (code: string | null) => void
}) {
  const toggle = () => onSelect(selected ? null : shape.code)
  return (
    <path
      className={styles.top}
      data-tier={tierOf(count)}
      data-dimmed={dimmed}
      d={shape.code === '47' ? `${shape.d}${ULLEUNG.d}` : shape.d}
      role="button"
      tabIndex={0}
      aria-pressed={selected}
      aria-label={`${shape.name} 축제 ${count}개`}
      onMouseEnter={() => onHover(shape.code)}
      onMouseLeave={() => onHover(null)}
      onFocus={() => onHover(shape.code)}
      onBlur={() => onHover(null)}
      onClick={(e) => { e.stopPropagation(); toggle() }}
      onKeyDown={(e) => {
        if (e.key === 'Enter' || e.key === ' ') { e.preventDefault(); toggle() }
        if (e.key === 'Escape') onSelect(null)
      }}
    />
  )
}

function Label({ shape, count, raised }: { shape: SidoShape; count: number; raised: boolean }) {
  const [x, y] = shape.label
  const onDark = !shape.leader && tierOf(count) >= 3
  const lift = raised ? -6 : 0
  return (
    <g className={styles.label} data-on-dark={onDark || undefined} data-active={raised || undefined} transform={`translate(0 ${lift})`}>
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
