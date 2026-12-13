import { useQuery } from '@tanstack/react-query'
import { useState } from 'react'
import type { Tier } from './tiers'
import styles from './SidoMap.module.css'

interface SigunguShape { code: string; name: string; d: string; label: [number, number]; size: number }
interface SigunguInset { code: string; name: string; note: string; box: { x: number; y: number; w: number; h: number }; d: string; label: [number, number] }
export interface SigunguMapData { sido: string; width: number; height: number; items: SigunguShape[]; insets: SigunguInset[] }

// 시군구 경로는 시도마다 따로 나뉜 파일이라, 시도를 눌렀을 때 그 시도 것만 받는다(브리프 9.4)
const loaders = import.meta.glob<SigunguMapData>('./sigungu/*.json', { import: 'default' })

const sigunguMapQuery = (sido: string) => ({
  queryKey: ['geo', 'sigungu', sido],
  queryFn: () => {
    const load = loaders[`./sigungu/${sido}.json`]
    if (!load) throw new Error(`시군구 지도 없음: ${sido}`)
    return load()
  },
  staleTime: Infinity,
})

const DEPTH = 5

/** 한 시도를 시군구 조각으로 나눈 판 모형. 전국 지도와 같은 그리는 법(옆면 → 윗면 → 떠오른 조각)을 쓴다. */
export function SigunguMap({ sido, sidoName, counts, tierOf, selected, onSelect }: {
  sido: string
  sidoName: string
  counts: Map<string, number>
  tierOf: (count: number) => Tier
  selected: string | null
  onSelect: (code: string | null) => void
}) {
  const { data, isError } = useQuery(sigunguMapQuery(sido))
  const [hovered, setHovered] = useState<string | null>(null)
  if (isError) return <p className={styles.mapError}>지도를 불러오지 못했어요. 아래 목록에서 지역을 골라 주세요.</p>
  if (!data) return <div className={styles.mapLoading} style={{ aspectRatio: '1 / 1' }} aria-hidden="true" />

  const all = [...data.items, ...data.insets]
  const count = (code: string) => counts.get(code) ?? 0
  const tier = (code: string) => tierOf(count(code))
  const toggle = (code: string) => onSelect(selected === code ? null : code)
  const raised = all.find((s) => s.code === (hovered ?? selected))
  const button = (s: { code: string; name: string; d: string }) => (
    <path
      key={s.code}
      className={styles.top}
      data-tier={tier(s.code)}
      data-picked={selected === s.code || undefined}
      d={s.d}
      role="button"
      tabIndex={0}
      aria-pressed={selected === s.code}
      aria-label={`${s.name}, 축제 ${count(s.code)}건`}
      onMouseEnter={() => setHovered(s.code)}
      onMouseLeave={() => setHovered(null)}
      onFocus={() => setHovered(s.code)}
      onBlur={() => setHovered(null)}
      onClick={(e) => { e.stopPropagation(); toggle(s.code) }}
      onKeyDown={(e) => {
        if (e.key === 'Enter' || e.key === ' ') { e.preventDefault(); toggle(s.code) }
      }}
    />
  )

  return (
    <div className={styles.stage}>
      <svg viewBox={`0 0 ${data.width} ${data.height}`} className={styles.map} role="group" aria-label={`${sidoName} 시군구별 축제 지도`}>
        <defs>
          <filter id="ground-detail" x="-10%" y="-10%" width="120%" height="130%">
            <feGaussianBlur stdDeviation="8" />
          </filter>
        </defs>

        <g className={styles.inset} aria-hidden="true">
          {data.insets.map((s) => (
            <g key={s.code}>
              <rect x={s.box.x} y={s.box.y} width={s.box.w} height={s.box.h} rx={6} />
              <text x={s.label[0]} y={s.label[1]} className={styles.islandName} textAnchor="middle">{s.note} {count(s.code)}</text>
            </g>
          ))}
        </g>

        <g className={styles.ground} filter="url(#ground-detail)" aria-hidden="true">
          {data.items.map((s) => <path key={s.code} d={s.d} transform={`translate(3 ${DEPTH + 8})`} />)}
        </g>
        <g aria-hidden="true">
          {all.map((s) => (
            <path key={s.code} className={styles.side} data-tier={tier(s.code)} d={s.d} transform={`translate(0 ${DEPTH})`} />
          ))}
        </g>
        {all.map(button)}

        {raised && (
          <g key={raised.code} className={styles.raised} aria-hidden="true">
            <path className={styles.side} data-tier={tier(raised.code)} d={raised.d} transform={`translate(0 ${DEPTH})`} />
            <path className={styles.top} data-tier={tier(raised.code)} data-picked={selected === raised.code || undefined} d={raised.d} />
          </g>
        )}

        <g className={`${styles.labels} ${styles.detailLabels}`} aria-hidden="true">
          {data.items.map((s) => {
            // 조각이 작으면 이름을 줄이거나 뺀다. 빠진 이름과 숫자는 지도 아래 목록에 항상 있다
            if (s.size < 34) return null
            const lift = raised?.code === s.code ? -6 : 0
            const small = s.size < 64
            return (
              <g key={s.code} className={styles.label} data-on-dark={tier(s.code) >= 3 || undefined} data-small={small || undefined}
                transform={`translate(0 ${lift})`}>
                <text x={s.label[0]} y={s.label[1] - 2} className={styles.name}>{s.name}</text>
                <text x={s.label[0]} y={s.label[1] + (small ? 11 : 14)} className={styles.count}>{count(s.code)}</text>
              </g>
            )
          })}
        </g>
      </svg>
    </div>
  )
}
