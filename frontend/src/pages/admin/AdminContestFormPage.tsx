import { useMutation, useQuery, useQueryClient } from '@tanstack/react-query'
import { type FormEvent, useState } from 'react'
import { Link, useNavigate, useParams } from 'react-router'
import { adminApi, adminQueries, type ContestInput } from '../../entities/admin/api'
import { HOST_TYPE_LABEL, PARTICIPATION_LABEL, PROGRESS_MODE_LABEL, SCHOOL_LEVEL_LABEL } from '../../entities/contest/labels'
import { contestQueries } from '../../entities/contest/queries'
import { festivalQueries } from '../../entities/festival/queries'
import type { Schemas } from '../../shared/api/client'
import { failureText } from '../../shared/api/failureText'
import { Button } from '../../shared/ui/Button'
import { Skeleton } from '../../shared/ui/Skeleton'
import { ErrorState } from '../../shared/ui/StateMessage'
import { Area, Check, Checks, Num, Pick, Section, Txt } from './formKit'
import { removeAt, replaceAt, setPrimary } from './listEdit'
import styles from './admin.module.css'

type LinkInput = Schemas['ContestLinkInput']
type ScheduleInput = Schemas['ScheduleInput']

const entries = <K extends string>(labels: Record<K, string>) => Object.entries(labels) as [K, string][]

const LINK_KINDS: [LinkInput['kind'], string][] = [
  ['OFFICIAL_APPLY', '공식 신청 페이지'], ['OFFICIAL_NOTICE', '공식 공고'], ['OFFICIAL_HOME', '주최 측 안내 페이지'],
  ['AGGREGATOR', '모음 사이트'], ['PRESS', '보도 자료'], ['OTHER', '그 밖'],
]
const SCHEDULE_KINDS: [ScheduleInput['kind'], string][] = [
  ['APPLY', '접수'], ['BRIEFING', '설명회'], ['PRELIM', '예선'], ['FINAL', '본선'], ['ANNOUNCE', '발표'], ['ETC', '그 밖'],
]
const SCHEDULE_METHODS: [NonNullable<ScheduleInput['method']>, string][] = [
  ['ONLINE', '온라인'], ['OFFLINE', '오프라인'], ['POSTAL', '우편'], ['MIXED', '여러 방법'],
]

const EMPTY: ContestInput = {
  title: '', hostName: '', organizerName: null, applyStart: null, applyEndDate: '', applyEndTime: null, firstCome: false,
  categoryIds: [], targets: [], participation: [], hostTypes: [], progressMode: null, teamMin: null, teamMax: null,
  recruitCount: null, ageMin: null, ageMax: null, regionRestrictionText: null, regionCodes: [], affiliationRestricted: false,
  affiliationText: null, eligibilityRaw: null, totalPrizeKrw: null, benefits: null, applyMethod: null, entryFee: null,
  internalNote: null, sourceUrl: null, lastVerifiedOn: null, links: [], schedules: [],
}
const NEW_LINK: LinkInput = { url: '', kind: 'OFFICIAL_APPLY', primary: false }
const NEW_SCHEDULE: ScheduleInput = {
  kind: 'ANNOUNCE', label: '', startDate: null, endDate: null, atTime: null, method: null, methodText: null, place: null, memo: null,
}

export function AdminContestFormPage() {
  const param = useParams().id
  const id = param == null ? null : Number(param)
  const query = useQuery({ ...adminQueries.contest(id ?? 0), enabled: id != null })

  if (id == null) return <ContestForm id={null} initial={EMPTY} />
  if (query.isPending) return <Skeleton height={480} />
  if (query.isError) return <ErrorState error={query.error} onRetry={() => void query.refetch()} subject="공모전을" />
  return <ContestForm key={id} id={id} initial={query.data} />
}

function ContestForm({ id, initial }: { id: number | null; initial: ContestInput }) {
  const [v, setV] = useState(initial)
  const set = (patch: Partial<ContestInput>) => setV((prev) => ({ ...prev, ...patch }))
  const navigate = useNavigate()
  const queryClient = useQueryClient()
  const categories = useQuery(contestQueries.categories())
  const regions = useQuery(festivalQueries.regions())
  const save = useMutation({
    mutationFn: () => adminApi.saveContest(id, { ...v, title: v.title.trim(), hostName: v.hostName.trim() }),
    onSuccess: async () => {
      await queryClient.invalidateQueries()
      navigate('/admin/contests')
    },
  })
  const submit = (e: FormEvent) => {
    e.preventDefault()
    save.mutate()
  }
  const ready = v.title.trim() !== '' && v.hostName.trim() !== '' && v.applyEndDate !== ''

  return (
    <form className={styles.stack} onSubmit={submit} noValidate>
      <div className={styles.titleRow}>
        <h1 className={styles.title}>{id == null ? '공모전 등록' : '공모전 수정'}</h1>
        <Link to="/admin/contests">목록으로</Link>
      </div>
      <p className={styles.muted}>공식 공고에서 확인한 값만 넣어요. 모르는 칸은 비워 두면 화면에 "주최 측 공지를 확인하세요"로 나와요.</p>

      <Section title="기본">
        <Txt label="공모전 이름" required maxLength={200} value={v.title} onChange={(x) => set({ title: x ?? '' })} />
        <Txt label="주최" required maxLength={300} value={v.hostName} onChange={(x) => set({ hostName: x ?? '' })} />
        <Txt label="주관" maxLength={300} value={v.organizerName} onChange={(organizerName) => set({ organizerName })} />
        <Checks legend="주최 종류" values={v.hostTypes} onChange={(hostTypes) => set({ hostTypes })} options={entries(HOST_TYPE_LABEL)} />
      </Section>

      <Section title="접수">
        <Txt label="접수 시작일" type="date" value={v.applyStart} onChange={(applyStart) => set({ applyStart })} />
        <Txt label="접수 마감일" type="date" required value={v.applyEndDate} onChange={(x) => set({ applyEndDate: x ?? '' })} />
        <Txt label="마감 시각" type="time" hint="비우면 그날 23:59로 봐요." value={v.applyEndTime}
          onChange={(applyEndTime) => set({ applyEndTime })} />
        <Check label="선착순 마감" checked={v.firstCome} onChange={(firstCome) => set({ firstCome })} />
        <Txt label="신청 방법" maxLength={200} value={v.applyMethod} onChange={(applyMethod) => set({ applyMethod })} />
        <Txt label="참가비" maxLength={200} value={v.entryFee} onChange={(entryFee) => set({ entryFee })} />
      </Section>

      <Section title="누가 참가할 수 있나">
        <Checks legend="대상" values={v.targets} onChange={(targets) => set({ targets })} options={entries(SCHOOL_LEVEL_LABEL)} />
        <Checks legend="참가 형태" values={v.participation} onChange={(participation) => set({ participation })}
          options={entries(PARTICIPATION_LABEL)} />
        <Num label="나이(만) 몇 세부터" value={v.ageMin} onChange={(ageMin) => set({ ageMin })} />
        <Num label="나이(만) 몇 세까지" value={v.ageMax} onChange={(ageMax) => set({ ageMax })} />
        <Num label="팀 최소 인원" value={v.teamMin} onChange={(teamMin) => set({ teamMin })} />
        <Num label="팀 최대 인원" value={v.teamMax} onChange={(teamMax) => set({ teamMax })} />
        <Num label="모집 인원(팀 수)" value={v.recruitCount} onChange={(recruitCount) => set({ recruitCount })} />
        <Pick label="진행 방식" unknown="모름" value={v.progressMode} onChange={(progressMode) => set({ progressMode })}
          options={entries(PROGRESS_MODE_LABEL)} />
        <Check label="소속 제한 있음" checked={v.affiliationRestricted} onChange={(affiliationRestricted) => set({ affiliationRestricted })} />
        <Txt label="소속 제한 내용" maxLength={300} value={v.affiliationText} onChange={(affiliationText) => set({ affiliationText })} />
        <Txt label="지역 제한 문구" maxLength={200} value={v.regionRestrictionText}
          onChange={(regionRestrictionText) => set({ regionRestrictionText })} />
        {regions.data && (
          <Checks legend="지역 제한(해당 시도)" values={v.regionCodes} onChange={(regionCodes) => set({ regionCodes })}
            options={regions.data.map((r) => [r.code, r.shortName ?? r.name] as const)} />
        )}
        <Area label="자격 원문" maxLength={5000} hint="공고에 적힌 자격 조건을 사실만 옮겨요." value={v.eligibilityRaw}
          onChange={(eligibilityRaw) => set({ eligibilityRaw })} />
      </Section>

      <Section title="분야">
        {categories.data?.map((group) => (
          <Checks key={group.id} legend={group.name} values={v.categoryIds} onChange={(categoryIds) => set({ categoryIds })}
            options={group.children.map((c) => [c.id, c.name] as const)} />
        ))}
      </Section>

      <Section title="상금과 혜택">
        <Num label="총상금(원)" hint="모르면 비워 둬요." value={v.totalPrizeKrw} onChange={(totalPrizeKrw) => set({ totalPrizeKrw })} />
        <Txt label="그 밖의 혜택" maxLength={300} value={v.benefits} onChange={(benefits) => set({ benefits })} />
      </Section>

      <section className={styles.panel} aria-labelledby="links">
        <h2 id="links" className={styles.heading}>링크</h2>
        {v.links.map((link, i) => (
          <div key={i} className={styles.repeat}>
            <Txt label={`링크 ${i + 1} 주소`} type="url" required hint="http:// 또는 https://로 시작" value={link.url}
              onChange={(x) => set({ links: replaceAt(v.links, i, { url: x ?? '' }) })} />
            <Pick label="종류" value={link.kind} options={LINK_KINDS}
              onChange={(kind) => set({ links: replaceAt(v.links, i, { kind: kind ?? 'OTHER' }) })} />
            <Check label="대표 링크(신청 버튼)" checked={link.primary} onChange={(on) => set({ links: setPrimary(v.links, i, on) })} />
            <Button variant="text" onClick={() => set({ links: removeAt(v.links, i) })}>링크 {i + 1} 지우기</Button>
          </div>
        ))}
        <Button onClick={() => set({ links: [...v.links, { ...NEW_LINK, primary: v.links.length === 0 }] })}>링크 더하기</Button>
      </section>

      <section className={styles.panel} aria-labelledby="schedules">
        <h2 id="schedules" className={styles.heading}>일정</h2>
        {v.schedules.map((s, i) => {
          const patch = (p: Partial<ScheduleInput>) => set({ schedules: replaceAt(v.schedules, i, p) })
          return (
            <div key={i} className={styles.repeat}>
              <Pick label={`일정 ${i + 1} 종류`} value={s.kind} options={SCHEDULE_KINDS} onChange={(kind) => patch({ kind: kind ?? 'ETC' })} />
              <Txt label="이름" required maxLength={100} value={s.label} onChange={(x) => patch({ label: x ?? '' })} />
              <Txt label="시작일" type="date" value={s.startDate} onChange={(startDate) => patch({ startDate })} />
              <Txt label="종료일" type="date" value={s.endDate} onChange={(endDate) => patch({ endDate })} />
              <Txt label="시각" type="time" value={s.atTime} onChange={(atTime) => patch({ atTime })} />
              <Pick label="방법" unknown="모름" value={s.method} options={SCHEDULE_METHODS} onChange={(method) => patch({ method })} />
              <Txt label="방법 설명" maxLength={100} value={s.methodText} onChange={(methodText) => patch({ methodText })} />
              <Txt label="장소" maxLength={200} value={s.place} onChange={(place) => patch({ place })} />
              <Txt label="메모" maxLength={300} value={s.memo} onChange={(memo) => patch({ memo })} />
              <Button variant="text" onClick={() => set({ schedules: removeAt(v.schedules, i) })}>일정 {i + 1} 지우기</Button>
            </div>
          )
        })}
        <Button onClick={() => set({ schedules: [...v.schedules, NEW_SCHEDULE] })}>일정 더하기</Button>
      </section>

      <Section title="출처와 확인">
        <Txt label="출처 주소" type="url" maxLength={1000} value={v.sourceUrl} onChange={(sourceUrl) => set({ sourceUrl })} />
        <Txt label="마지막으로 확인한 날" type="date" value={v.lastVerifiedOn} onChange={(lastVerifiedOn) => set({ lastVerifiedOn })} />
        <Area label="운영 메모(공개 안 됨)" maxLength={500} value={v.internalNote} onChange={(internalNote) => set({ internalNote })} />
      </Section>

      {save.isError && <p className={styles.error} role="alert">{failureText(save.error)}</p>}
      <div className={styles.actions}>
        <Button type="submit" variant="primary" disabled={!ready || save.isPending}>
          {save.isPending ? '저장하는 중' : id == null ? '공모전 등록하기' : '수정한 내용 저장하기'}
        </Button>
      </div>
    </form>
  )
}
