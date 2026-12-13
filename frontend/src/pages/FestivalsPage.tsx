import { useInfiniteQuery, useQuery } from '@tanstack/react-query'
import { useEffect, useMemo } from 'react'
import { Link } from 'react-router'
import { formatDate } from '../entities/contest/labels'
import { FestivalCard, FestivalCardSkeleton } from '../entities/festival/FestivalCard'
import { festivalQueries } from '../entities/festival/queries'
import { useFestivalFilters } from '../entities/festival/useFestivalFilters'
import { PeriodPicker } from '../features/festival-filter/PeriodPicker'
import { FestivalMap } from '../features/festival-map/FestivalMap'
import { tierScale } from '../features/festival-map/tiers'
import type { Schemas } from '../shared/api/client'
import { useCurrentYear } from '../shared/lib/useCurrentYear'
import { Button } from '../shared/ui/Button'
import { LoadMore } from '../shared/ui/LoadMore'
import { ErrorState } from '../shared/ui/StateMessage'
import styles from './FestivalsPage.module.css'

type RegionCount = Schemas['RegionCount']

const byCountThenCode = (a: RegionCount, b: RegionCount) => b.count - a.count || a.code.localeCompare(b.code)
const toMap = (regions: RegionCount[] | undefined) => new Map((regions ?? []).map((r) => [r.code, r.count]))
const maxOf = (regions: RegionCount[] | undefined) => Math.max(0, ...(regions ?? []).map((r) => r.count))

/**
 * 축제 전국 지도(S05). 지도는 보는 방법의 하나이고, 같은 숫자를 옆(아래) 목록으로 항상 함께 보여 준다(FE-04).
 * 시도, 시군구, 기간은 주소에 담겨서 공유와 뒤로 가기가 된다.
 */
export function FestivalsPage() {
  const { filters, range, today, update, search } = useFestivalFilters()
  const year = useCurrentYear()
  const { sido, sigungu } = filters

  const national = useQuery(festivalQueries.regionCounts(range, null))
  const local = useQuery({ ...festivalQueries.regionCounts(range, sido), enabled: sido != null })
  const list = useInfiniteQuery({ ...festivalQueries.list(range, sido, sigungu), enabled: sido != null })

  const sidoRegions = national.data?.regions
  // 앞 시도의 숫자가 잠깐 남아 있을 수 있으므로(부드러운 전환용) 지금 시도의 응답일 때만 쓴다
  const localData = local.data?.sido === sido ? local.data : undefined
  const sidoScale = useMemo(() => tierScale(maxOf(sidoRegions)), [sidoRegions])
  const sigunguScale = useMemo(() => tierScale(maxOf(localData?.regions)), [localData])
  const sidoCounts = useMemo(() => toMap(sidoRegions), [sidoRegions])
  const sigunguCounts = useMemo(() => toMap(localData?.regions), [localData])

  const sidoName = sidoRegions?.find((r) => r.code === sido)?.name
  const sigunguName = localData?.regions.find((r) => r.code === sigungu)?.name
  const scale = sido ? sigunguScale : sidoScale
  const back = () => update({ sido: null })

  useEffect(() => {
    if (!sido) return
    const onKey = (e: KeyboardEvent) => { if (e.key === 'Escape') update({ sido: null }) }
    document.addEventListener('keydown', onKey)
    return () => document.removeEventListener('keydown', onKey)
  }, [sido, update])

  const total = sido ? list.data?.pages[0]?.totalCount : national.data?.total
  const festivals = list.data?.pages.flatMap((p) => p.items) ?? []
  const placeName = [sidoName, sigunguName].filter(Boolean).join(' ')

  return (
    <div className={styles.page}>
      <header className={styles.head}>
        <h1 className={styles.title}>{sido ? `${placeName} 축제` : '전국 축제 지도'}</h1>
        <p className={styles.sub} aria-live="polite">
          {rangeText(range, year)} 축제 {total != null ? <strong>{total.toLocaleString('ko-KR')}개</strong> : ''}
        </p>
        {sido && <Button onClick={back}>전국 보기</Button>}
      </header>

      <PeriodPicker filters={filters} today={today} update={update} />

      {national.isError ? (
        <ErrorState subject="축제" error={national.error} onRetry={() => national.refetch()} />
      ) : (
        <div className={styles.body}>
          <div className={styles.mapCol}>
            <FestivalMap
              sido={sido}
              sigungu={sigungu}
              sidoCounts={sidoCounts}
              sigunguCounts={sigunguCounts}
              sidoTier={sidoScale.tierOf}
              sigunguTier={sigunguScale.tierOf}
              onSelectSido={(code) => update({ sido: code })}
              onSelectSigungu={(code) => update({ sigungu: code })}
              onBack={back}
            />
            <ol className={styles.legend} aria-label="색 단계">
              {scale.legend.map((label, i) => (
                <li key={i}><span className={styles.swatch} data-tier={i} />{label}</li>
              ))}
            </ol>
          </div>

          <div className={styles.side}>
            {sido == null ? (
              <section className={styles.panel} aria-labelledby="region-counts-title">
                <h2 id="region-counts-title" className={styles.panelTitle}>지역별 축제 수</h2>
                <ul className={styles.ranks}>
                  {[...(sidoRegions ?? [])].sort(byCountThenCode).map((r) => (
                    <li key={r.code}>
                      <button type="button" onClick={() => update({ sido: r.code })} className={styles.rank}>
                        <span className={styles.swatch} data-tier={sidoScale.tierOf(r.count)} />
                        <span className={styles.rname}>{r.name}</span>
                        <span className={styles.rcount}>{r.count}개</span>
                      </button>
                    </li>
                  ))}
                </ul>
              </section>
            ) : (
              <>
                <section className={styles.panel} aria-labelledby="region-counts-title">
                  <h2 id="region-counts-title" className={styles.panelTitle}>{sidoName} 시군구별 축제 수</h2>
                  {local.isError ? (
                    <ErrorState subject="축제" error={local.error} onRetry={() => local.refetch()} />
                  ) : (
                    <>
                      <ul className={styles.ranks}>
                        {[...(localData?.regions ?? [])].sort(byCountThenCode).map((r) => (
                          <li key={r.code}>
                            <button type="button" className={styles.rank} aria-pressed={sigungu === r.code}
                              onClick={() => update({ sigungu: sigungu === r.code ? null : r.code })}>
                              <span className={styles.swatch} data-tier={sigunguScale.tierOf(r.count)} />
                              <span className={styles.rname}>{r.name}</span>
                              <span className={styles.rcount}>{r.count}개</span>
                            </button>
                          </li>
                        ))}
                      </ul>
                      {localData != null && localData.unknownCount > 0 && (
                        <p className={styles.note}>
                          시군구가 등록되지 않은 축제가 {localData.unknownCount}개 더 있어요. {sidoName} 전체 목록에서 볼 수 있어요.
                        </p>
                      )}
                    </>
                  )}
                </section>

                <section aria-labelledby="festival-list-title" aria-live="polite">
                  <h2 id="festival-list-title" className={styles.listTitle}>{placeName} 축제 목록</h2>
                  {list.isPending ? (
                    <ul className={styles.cards} aria-busy="true" aria-label="축제를 불러오는 중">
                      {Array.from({ length: 3 }, (_, i) => <FestivalCardSkeleton key={i} />)}
                    </ul>
                  ) : list.isError && festivals.length === 0 ? (
                    <ErrorState subject="축제" error={list.error} onRetry={() => list.refetch()} />
                  ) : festivals.length === 0 ? (
                    <div className={styles.empty}>
                      <p>이 기간에 {placeName}에서 열리는 축제가 아직 등록되지 않았어요.</p>
                      {filters.period !== 'all' && (
                        <Button onClick={() => update({ period: 'all', from: null, to: null })}>오늘부터 전부 보기</Button>
                      )}
                    </div>
                  ) : (
                    <>
                      <ul className={styles.cards}>
                        {festivals.map((f) => <FestivalCard key={f.id} festival={f} currentYear={year} search={search} />)}
                      </ul>
                      {list.hasNextPage && (
                        <LoadMore loading={list.isFetchingNextPage} auto={!list.isError} onLoad={() => list.fetchNextPage()} />
                      )}
                      {list.isError && <ErrorState subject="축제" error={list.error} onRetry={() => list.fetchNextPage()} />}
                    </>
                  )}
                </section>
              </>
            )}

            <nav className={styles.more} aria-label="축제를 찾는 다른 방법">
              <Link to={{ pathname: '/festivals/list', search }}>목록으로 보기</Link>
              <Link to="/festivals/nearby">내 주변 축제</Link>
            </nav>
          </div>
        </div>
      )}

      <p className={styles.source}>
        지역 경계는 통계청 통계지리정보서비스(SGIS)가 공공누리 제1유형으로 개방한 행정동 경계를 가공한 자료(vuski/admdongkor, CC BY 4.0,
        2026년 10월 기준)를 시군구 단위로 합치고 단순화해 그렸어요.
      </p>
    </div>
  )
}

function rangeText(range: { from: string; to: string | null }, year: number): string {
  if (range.to == null) return `${formatDate(range.from, year)}부터 열리는`
  if (range.to === range.from) return `${formatDate(range.from, year)}에 열리는`
  return `${formatDate(range.from, year)} ~ ${formatDate(range.to, year)}에 열리는`
}
