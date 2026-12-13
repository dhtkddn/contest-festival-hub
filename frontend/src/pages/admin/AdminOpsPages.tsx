import { useMutation, useQuery, useQueryClient } from '@tanstack/react-query'
import { useState } from 'react'
import { Link } from 'react-router'
import { adminApi, adminQueries, type FeedbackStatus } from '../../entities/admin/api'
import type { Schemas } from '../../shared/api/client'
import { failureText } from '../../shared/api/failureText'
import { Button } from '../../shared/ui/Button'
import { Skeleton } from '../../shared/ui/Skeleton'
import { ErrorState, StateMessage } from '../../shared/ui/StateMessage'
import styles from './admin.module.css'

/** '2026-12-13T04:00:12.123' → '2026-12-13 04:00' */
function when(iso: string): string {
  return iso.slice(0, 16).replace('T', ' ')
}

export function AdminLinksPage() {
  const query = useQuery(adminQueries.deadLinks())
  if (query.isPending) return <Skeleton height={240} />
  if (query.isError) return <ErrorState error={query.error} onRetry={() => void query.refetch()} subject="링크 점검 결과를" />
  return (
    <div className={styles.stack}>
      <h1 className={styles.title}>죽은 링크</h1>
      <p className={styles.muted}>
        매일 새벽 4시에 아직 끝나지 않은 공모전과 축제의 링크를 열어 봐요. 연속으로 실패한 횟수가 많을수록 위에 나와요.
        자동으로 숨기지는 않으니, 공식 페이지를 확인하고 링크를 고치거나 숨겨 주세요.
      </p>
      {query.data.length === 0 ? (
        <StateMessage title="실패한 링크가 없어요" />
      ) : (
        <ul className={styles.rows}>
          {query.data.map((l) => {
            const kind = l.targetType === 'CONTEST' ? 'contests' : 'festivals'
            return (
              <li key={`${l.targetType}-${l.targetId}-${l.url}`} className={styles.row}>
                <div className={styles.rowMain}>
                  <Link to={`/admin/${kind}/${l.targetId}`} className={styles.rowTitle}>{l.title}</Link>
                  <p className={styles.rowSub}>
                    <a href={l.url} target="_blank" rel="noopener noreferrer">{l.url}</a>
                  </p>
                  <p className={styles.rowSub}>
                    {l.lastStatus ? `응답 ${l.lastStatus}` : '연결 안 됨 또는 막은 주소'}, 연속 {l.failCount}번 실패, 마지막 점검 {when(l.lastCheckedAt)}
                  </p>
                </div>
              </li>
            )
          })}
        </ul>
      )}
    </div>
  )
}

const STATUS_LABEL: Record<FeedbackStatus, string> = {
  NEW: '새 의견', CHECKED: '확인함', PLANNED: '반영 예정', DONE: '반영함', REJECTED: '반영 안 함',
}
const FOUND_LABEL: Record<string, string> = { FOUND: '찾았다', PARTLY: '일부만 찾았다', NOT_FOUND: '못 찾았다' }
const STATUSES = Object.keys(STATUS_LABEL) as FeedbackStatus[]

export function AdminFeedbackPage() {
  const [filter, setFilter] = useState<FeedbackStatus | null>('NEW')
  const query = useQuery(adminQueries.feedback(filter))
  return (
    <div className={styles.stack}>
      <h1 className={styles.title}>의견함</h1>
      <div className={styles.filters} role="group" aria-label="처리 상태로 거르기">
        <Button variant={filter == null ? 'primary' : 'secondary'} aria-pressed={filter == null} onClick={() => setFilter(null)}>전체</Button>
        {STATUSES.map((s) => (
          <Button key={s} variant={filter === s ? 'primary' : 'secondary'} aria-pressed={filter === s} onClick={() => setFilter(s)}>
            {STATUS_LABEL[s]}
          </Button>
        ))}
      </div>
      {query.isPending && <Skeleton height={240} />}
      {query.isError && <ErrorState error={query.error} onRetry={() => void query.refetch()} subject="의견을" />}
      {query.data && query.data.length === 0 && <StateMessage title="여기에 해당하는 의견이 없어요" />}
      {query.data && query.data.length > 0 && (
        <ul className={styles.rows}>
          {query.data.map((row) => <FeedbackItem key={row.id} row={row} />)}
        </ul>
      )}
    </div>
  )
}

function FeedbackItem({ row }: { row: Schemas['FeedbackRow'] }) {
  const queryClient = useQueryClient()
  const [status, setStatus] = useState(row.status)
  const [reason, setReason] = useState(row.rejectReason ?? '')
  const save = useMutation({
    mutationFn: () => adminApi.updateFeedback(row.id, status, status === 'REJECTED' ? reason.trim() || null : null),
    onSuccess: () => queryClient.invalidateQueries({ queryKey: ['admin'] }),
  })
  const changed = status !== row.status || (status === 'REJECTED' && reason !== (row.rejectReason ?? ''))
  return (
    <li className={styles.rowBlock}>
      <p className={styles.message}>{row.message}</p>
      <p className={styles.rowSub}>
        {when(row.createdAt)}{row.choiceAnswer ? `, 찾던 것을 ${FOUND_LABEL[row.choiceAnswer] ?? row.choiceAnswer}` : ''}
      </p>
      <div className={styles.inline}>
        <label className={styles.field}>
          <span className={styles.label}>처리 상태</span>
          <select className={styles.input} value={status} onChange={(e) => setStatus(e.target.value as FeedbackStatus)}>
            {STATUSES.map((s) => <option key={s} value={s}>{STATUS_LABEL[s]}</option>)}
          </select>
        </label>
        {status === 'REJECTED' && (
          <label className={styles.field}>
            <span className={styles.label}>반영하지 않는 이유</span>
            <input className={styles.input} maxLength={200} value={reason} onChange={(e) => setReason(e.target.value)} />
          </label>
        )}
        <Button onClick={() => save.mutate()} disabled={!changed || save.isPending}>상태 저장하기</Button>
      </div>
      {save.isError && <p className={styles.error} role="alert">{failureText(save.error)}</p>}
    </li>
  )
}

const ACTION_LABEL: Record<string, string> = {
  CREATE: '등록', UPDATE: '수정', HIDE: '숨김', UNHIDE: '다시 보이기', IMPORT: 'CSV 등록', STATUS: '상태 변경',
}
const TARGET_LABEL: Record<string, string> = { CONTEST: '공모전', FESTIVAL: '축제', FEEDBACK: '의견', ADMIN: '관리자' }

export function AdminAuditPage() {
  const query = useQuery(adminQueries.audit())
  if (query.isPending) return <Skeleton height={240} />
  if (query.isError) return <ErrorState error={query.error} onRetry={() => void query.refetch()} subject="작업 기록을" />
  return (
    <div className={styles.stack}>
      <h1 className={styles.title}>작업 기록</h1>
      <p className={styles.muted}>관리자가 한 등록, 수정, 숨김, CSV 등록, 의견 처리를 최근 200건까지 보여 줘요. 고치거나 지울 수 없어요.</p>
      {query.data.length === 0 ? (
        <StateMessage title="아직 기록이 없어요" />
      ) : (
        <ul className={styles.rows}>
          {query.data.map((a) => (
            <li key={a.id} className={styles.rowBlock}>
              <p className={styles.rowTitle}>
                {TARGET_LABEL[a.targetType] ?? a.targetType}{a.targetId != null ? ` ${a.targetId}번` : ''} {ACTION_LABEL[a.action] ?? a.action}
              </p>
              <p className={styles.rowSub}>{when(a.at)}, {a.adminEmail}</p>
              {a.diff && (
                <details>
                  <summary>바꾼 뒤의 값 보기</summary>
                  <pre className={styles.diff}>{a.diff}</pre>
                </details>
              )}
            </li>
          ))}
        </ul>
      )}
    </div>
  )
}
