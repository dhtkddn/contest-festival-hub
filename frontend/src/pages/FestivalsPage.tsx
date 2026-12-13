import { useEffect, useMemo, useState } from 'react'
import { FESTIVAL_SNAPSHOT } from '../features/festival-map/festivalSnapshot.generated'
import { SidoMap } from '../features/festival-map/SidoMap'
import { SIDO_SHAPES } from '../features/festival-map/sidoShapes.generated'
import { countBySido, TIER_LEGEND, tierOf } from '../features/festival-map/tiers'
import { formatDate } from '../entities/contest/labels'
import { Button } from '../shared/ui/Button'
import { useCurrentYear } from '../shared/lib/useCurrentYear'
import styles from './FestivalsPage.module.css'

const NAMES = new Map(SIDO_SHAPES.map((s) => [s.code, s.name]))

/**
 * 축제 전국 지도 시안(관문 B). 지역별 숫자는 사용자가 준 초기 데이터 14건에서 센 실제 값이다.
 * 4단계에서 /festivals/region-counts API, 기간 선택, 시군구 경계로 바꾼다.
 */
export function FestivalsPage() {
  const [today] = useState(() => new Intl.DateTimeFormat('sv-SE', { timeZone: 'Asia/Seoul' }).format(new Date()))
  const year = useCurrentYear()
  const [selected, setSelected] = useState<string | null>(null)
  const bySido = useMemo(() => countBySido(FESTIVAL_SNAPSHOT, today), [today])
  const counts = useMemo(() => new Map([...bySido].map(([k, v]) => [k, v.length])), [bySido])
  const total = [...counts.values()].reduce((a, b) => a + b, 0)
  const ranked = SIDO_SHAPES.map((s) => ({ code: s.code, name: s.name, count: counts.get(s.code) ?? 0 }))
    .sort((a, b) => b.count - a.count || a.code.localeCompare(b.code))
  const picked = selected ? bySido.get(selected) ?? [] : []

  useEffect(() => {
    if (!selected) return
    const onKey = (e: KeyboardEvent) => { if (e.key === 'Escape') setSelected(null) }
    document.addEventListener('keydown', onKey)
    return () => document.removeEventListener('keydown', onKey)
  }, [selected])

  return (
    <div className={styles.page}>
      <header className={styles.head}>
        <h1 className={styles.title}>{selected ? `${NAMES.get(selected)} 축제` : '전국 축제 지도'}</h1>
        <p className={styles.sub}>
          {formatDate(today, year)}부터 열리는 축제 {selected ? picked.length : total}개
        </p>
        {selected && <Button onClick={() => setSelected(null)}>전국 보기</Button>}
      </header>

      <div className={styles.body}>
        <div className={styles.mapCol}>
          <SidoMap counts={counts} selected={selected} onSelect={setSelected} />
          <ol className={styles.legend} aria-label="색 단계">
            {TIER_LEGEND.map((label, i) => (
              <li key={label}><span className={styles.swatch} data-tier={i} />{label}</li>
            ))}
          </ol>
        </div>

        <section className={styles.panel} aria-live="polite" aria-label={selected ? `${NAMES.get(selected)} 축제 목록` : '지역별 축제 수'}>
          {selected ? (
            picked.length === 0 ? (
              <p className={styles.empty}>이 지역에 등록된 축제가 아직 없어요. 다른 지역을 눌러 보세요.</p>
            ) : (
              <ul className={styles.festivals}>
                {picked.map((f) => (
                  <li key={f.name}>
                    <p className={styles.fname}>{f.name}</p>
                    <p className={styles.fmeta}>
                      {f.sigungu ?? NAMES.get(selected)}
                      <span>{f.start ? formatDate(f.start, year) : '시작일 미정'} ~ {f.end ? formatDate(f.end, year) : '종료일 미정'}</span>
                    </p>
                  </li>
                ))}
              </ul>
            )
          ) : (
            <ul className={styles.ranks}>
              {ranked.map((r) => (
                <li key={r.code}>
                  <button type="button" onClick={() => setSelected(r.code)} className={styles.rank}>
                    <span className={styles.swatch} data-tier={tierOf(r.count)} />
                    <span className={styles.rname}>{r.name}</span>
                    <span className={styles.rcount}>{r.count}개</span>
                  </button>
                </li>
              ))}
            </ul>
          )}
        </section>
      </div>

      <p className={styles.source}>
        시안 화면이에요. 지역 경계는 통계청 센서스용 행정구역경계(2013)로 그렸고, 축제는 문화체육관광부 축제 목록 등에서 모은 초기 데이터 14건이에요.
      </p>
    </div>
  )
}
