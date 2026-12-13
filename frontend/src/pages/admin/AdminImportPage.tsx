import { useMutation, useQueryClient } from '@tanstack/react-query'
import { type ChangeEvent, useState } from 'react'
import { adminApi } from '../../entities/admin/api'
import { failureText } from '../../shared/api/failureText'
import { Button } from '../../shared/ui/Button'
import styles from './admin.module.css'

const CONTEST_MAX = 1_000_000 // 서버 제한과 같은 값(1MB, 5MB)
const FESTIVAL_MAX = 5_000_000

/** 파일을 서버에 저장하지 않는다. 브라우저가 읽은 글자를 그대로 보내고, 서버가 크기와 형식을 다시 검사한다. */
function useCsvFile(maxBytes: number) {
  const [file, setFile] = useState<{ name: string; text: string } | null>(null)
  const [problem, setProblem] = useState<string | null>(null)
  const pick = async (e: ChangeEvent<HTMLInputElement>) => {
    const picked = e.target.files?.[0]
    setFile(null)
    setProblem(null)
    if (!picked) return
    if (picked.size > maxBytes) {
      setProblem(`파일이 너무 커요(${Math.round(maxBytes / 1_000_000)}MB까지).`)
      return
    }
    setFile({ name: picked.name, text: await picked.text() })
  }
  return { file, problem, pick }
}

export function AdminImportPage() {
  return (
    <div className={styles.stack}>
      <h1 className={styles.title}>CSV 등록</h1>
      <ContestImport />
      <FestivalImport />
    </div>
  )
}

function ContestImport() {
  const csv = useCsvFile(CONTEST_MAX)
  const queryClient = useQueryClient()
  const run = useMutation({
    mutationFn: (dryRun: boolean) => adminApi.importContests(csv.file!.text, dryRun),
    onSuccess: (report) => {
      if (report.applied) void queryClient.invalidateQueries()
    },
  })
  const report = run.data
  // 검사에서 오류가 없을 때만, 그리고 검사한 바로 그 파일일 때만 넣게 한다
  const checked = report != null && !report.applied && report.errors.length === 0

  return (
    <section className={styles.panel} aria-labelledby="import-contests">
      <h2 id="import-contests" className={styles.heading}>공모전 CSV</h2>
      <p className={styles.muted}>
        저장소의 data/initial/contests.csv와 같은 열 이름을 써요(UTF-8, 1MB까지). 먼저 검사하고, 문제가 없으면 넣어요.
        한 줄이라도 읽지 못하면 아무것도 넣지 않아요.
      </p>
      <label className={styles.field}>
        <span className={styles.label}>공모전 CSV 파일</span>
        <input type="file" accept=".csv,text/csv" onChange={(e) => { run.reset(); void csv.pick(e) }} />
      </label>
      {csv.problem && <p className={styles.error} role="alert">{csv.problem}</p>}
      {run.isError && <p className={styles.error} role="alert">{failureText(run.error)}</p>}
      {report && (
        <div className={styles.report} role="status">
          <p>
            {report.applied ? '넣었어요.' : '검사 결과예요(아직 넣지 않았어요).'} 모두 {report.total}줄, 새로 넣을 것 {report.added}건,
            이미 있는 것 {report.existing}건.
          </p>
          <Messages title="오류" items={report.errors} />
          <Messages title="확인할 점" items={report.warnings} />
        </div>
      )}
      <div className={styles.actions}>
        <Button onClick={() => run.mutate(true)} disabled={!csv.file || run.isPending}>검사하기</Button>
        <Button variant="primary" onClick={() => run.mutate(false)} disabled={!checked || run.isPending}>
          검사한 파일 넣기
        </Button>
      </div>
    </section>
  )
}

function FestivalImport() {
  const csv = useCsvFile(FESTIVAL_MAX)
  const queryClient = useQueryClient()
  const run = useMutation({
    mutationFn: () => adminApi.importFestivals(csv.file!.text),
    onSuccess: () => queryClient.invalidateQueries(),
  })
  const report = run.data

  return (
    <section className={styles.panel} aria-labelledby="import-festivals">
      <h2 id="import-festivals" className={styles.heading}>공공데이터 축제 CSV</h2>
      <p className={styles.muted}>
        공공데이터포털의 전국문화축제표준데이터 CSV를 UTF-8로 저장해서 올려요(5MB까지). 이미 있는 축제는 새 값으로 고치고,
        읽지 못한 줄은 건너뛰어요.
      </p>
      <label className={styles.field}>
        <span className={styles.label}>축제 CSV 파일</span>
        <input type="file" accept=".csv,text/csv" onChange={(e) => { run.reset(); void csv.pick(e) }} />
      </label>
      {csv.problem && <p className={styles.error} role="alert">{csv.problem}</p>}
      {run.isError && <p className={styles.error} role="alert">{failureText(run.error)}</p>}
      {report && (
        <div className={styles.report} role="status">
          <p>넣었어요. 새로 {report.inserted}건, 고침 {report.updated}건, 건너뜀 {report.skipped}건.</p>
          <Messages title="확인할 점" items={report.warnings} />
        </div>
      )}
      <div className={styles.actions}>
        <Button variant="primary" onClick={() => run.mutate()} disabled={!csv.file || run.isPending}>
          {run.isPending ? '넣는 중' : '축제 넣기'}
        </Button>
      </div>
    </section>
  )
}

function Messages({ title, items }: { title: string; items: string[] }) {
  if (items.length === 0) return null
  return (
    <>
      <p className={styles.label}>{title} {items.length}건</p>
      <ul className={styles.messages}>
        {items.slice(0, 50).map((m, i) => <li key={i}>{m}</li>)}
      </ul>
      {items.length > 50 && <p className={styles.muted}>앞의 50건만 보여 줘요.</p>}
    </>
  )
}
