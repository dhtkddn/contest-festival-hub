import { useMutation, useQuery, useQueryClient } from '@tanstack/react-query'
import { type FormEvent, useState } from 'react'
import { Link, useNavigate, useParams } from 'react-router'
import { adminApi, adminQueries, type FestivalInput } from '../../entities/admin/api'
import { festivalQueries } from '../../entities/festival/queries'
import type { Schemas } from '../../shared/api/client'
import { failureText } from '../../shared/api/failureText'
import { Button } from '../../shared/ui/Button'
import { Skeleton } from '../../shared/ui/Skeleton'
import { ErrorState } from '../../shared/ui/StateMessage'
import { Area, Check, Num, Pick, Section, Txt } from './formKit'
import { removeAt, replaceAt, setPrimary } from './listEdit'
import styles from './admin.module.css'

type LinkInput = Schemas['FestivalLinkInput']

const LINK_KINDS: [LinkInput['kind'], string][] = [
  ['OFFICIAL', '공식 페이지'], ['GOV_LIST', '정부 축제 목록'], ['TOURISM_ORG', '관광공사 안내'], ['AGGREGATOR', '모음 글'],
]

const EMPTY: FestivalInput = {
  name: '', sidoCode: '', sigunguCode: null, place: null, roadAddress: null, jibunAddress: null, latitude: null, longitude: null,
  startDate: '', endDate: null, openingHours: null, fee: null, contact: null, organizer: null, note: null, sourceUrl: null,
  lastVerifiedOn: null, links: [],
}

export function AdminFestivalFormPage() {
  const param = useParams().id
  const id = param == null ? null : Number(param)
  const query = useQuery({ ...adminQueries.festival(id ?? 0), enabled: id != null })

  if (id == null) return <FestivalForm id={null} initial={EMPTY} />
  if (query.isPending) return <Skeleton height={480} />
  if (query.isError) return <ErrorState error={query.error} onRetry={() => void query.refetch()} subject="축제를" />
  return <FestivalForm key={id} id={id} initial={query.data} />
}

function FestivalForm({ id, initial }: { id: number | null; initial: FestivalInput }) {
  const [v, setV] = useState(initial)
  const set = (patch: Partial<FestivalInput>) => setV((prev) => ({ ...prev, ...patch }))
  const navigate = useNavigate()
  const queryClient = useQueryClient()
  const regions = useQuery(festivalQueries.regions())
  const sido = regions.data?.find((r) => r.code === v.sidoCode)
  const save = useMutation({
    mutationFn: () => adminApi.saveFestival(id, { ...v, name: v.name.trim() }),
    onSuccess: async () => {
      await queryClient.invalidateQueries()
      navigate('/admin/festivals')
    },
  })
  const submit = (e: FormEvent) => {
    e.preventDefault()
    save.mutate()
  }
  const ready = v.name.trim() !== '' && v.sidoCode !== '' && v.startDate !== ''

  return (
    <form className={styles.stack} onSubmit={submit} noValidate>
      <div className={styles.titleRow}>
        <h1 className={styles.title}>{id == null ? '축제 등록' : '축제 수정'}</h1>
        <Link to="/admin/festivals">목록으로</Link>
      </div>
      <p className={styles.muted}>공식 안내에서 확인한 값만 넣어요. 모르는 칸은 비워 둬요.</p>

      <Section title="기본">
        <Txt label="축제 이름" required maxLength={200} value={v.name} onChange={(x) => set({ name: x ?? '' })} />
        <Txt label="시작일" type="date" required value={v.startDate} onChange={(x) => set({ startDate: x ?? '' })} />
        <Txt label="종료일" type="date" hint="모르면 비워 둬요." value={v.endDate} onChange={(endDate) => set({ endDate })} />
        <Txt label="운영 시간" maxLength={200} value={v.openingHours} onChange={(openingHours) => set({ openingHours })} />
        <Txt label="요금" maxLength={200} value={v.fee} onChange={(fee) => set({ fee })} />
        <Txt label="주최" maxLength={300} value={v.organizer} onChange={(organizer) => set({ organizer })} />
        <Txt label="문의 전화" maxLength={100} value={v.contact} onChange={(contact) => set({ contact })} />
      </Section>

      <Section title="어디서">
        <Pick label="시도 (필수)" unknown="시도를 골라 주세요" value={v.sidoCode || null}
          onChange={(code) => set({ sidoCode: code ?? '', sigunguCode: null })}
          options={(regions.data ?? []).map((r) => [r.code, r.name] as const)} />
        <Pick label="시군구" unknown="모름" value={v.sigunguCode} onChange={(sigunguCode) => set({ sigunguCode })}
          options={(sido?.sigungu ?? []).map((g) => [g.code, g.name] as const)} />
        <Txt label="장소" maxLength={300} value={v.place} onChange={(place) => set({ place })} />
        <Txt label="도로명 주소" maxLength={300} value={v.roadAddress} onChange={(roadAddress) => set({ roadAddress })} />
        <Txt label="지번 주소" maxLength={300} value={v.jibunAddress} onChange={(jibunAddress) => set({ jibunAddress })} />
        <Num label="위도" step="any" hint="예: 37.5665. 모르면 비워 둬요(내 주변 찾기에서만 빠져요)." value={v.latitude}
          onChange={(latitude) => set({ latitude })} />
        <Num label="경도" step="any" hint="예: 126.9780" value={v.longitude} onChange={(longitude) => set({ longitude })} />
      </Section>

      <section className={styles.panel} aria-labelledby="links">
        <h2 id="links" className={styles.heading}>링크</h2>
        {v.links.map((link, i) => (
          <div key={i} className={styles.repeat}>
            <Txt label={`링크 ${i + 1} 주소`} type="url" required hint="http:// 또는 https://로 시작" value={link.url}
              onChange={(x) => set({ links: replaceAt(v.links, i, { url: x ?? '' }) })} />
            <Pick label="종류" value={link.kind} options={LINK_KINDS}
              onChange={(kind) => set({ links: replaceAt(v.links, i, { kind: kind ?? 'OFFICIAL' }) })} />
            <Check label="대표 링크" checked={link.primary} onChange={(on) => set({ links: setPrimary(v.links, i, on) })} />
            <Button variant="text" onClick={() => set({ links: removeAt(v.links, i) })}>링크 {i + 1} 지우기</Button>
          </div>
        ))}
        <Button onClick={() => set({ links: [...v.links, { url: '', kind: 'OFFICIAL', primary: v.links.length === 0 }] })}>
          링크 더하기
        </Button>
      </section>

      <Section title="출처와 확인">
        <Txt label="출처 주소" type="url" maxLength={1000} value={v.sourceUrl} onChange={(sourceUrl) => set({ sourceUrl })} />
        <Txt label="마지막으로 확인한 날" type="date" value={v.lastVerifiedOn} onChange={(lastVerifiedOn) => set({ lastVerifiedOn })} />
        <Area label="안내 메모" maxLength={500} value={v.note} onChange={(note) => set({ note })} />
      </Section>

      {save.isError && <p className={styles.error} role="alert">{failureText(save.error)}</p>}
      <div className={styles.actions}>
        <Button type="submit" variant="primary" disabled={!ready || save.isPending}>
          {save.isPending ? '저장하는 중' : id == null ? '축제 등록하기' : '수정한 내용 저장하기'}
        </Button>
      </div>
    </form>
  )
}
