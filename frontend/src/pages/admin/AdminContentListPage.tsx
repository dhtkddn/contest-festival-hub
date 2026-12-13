import { useMutation, useQuery, useQueryClient } from '@tanstack/react-query'
import { type FormEvent, useState } from 'react'
import { Link } from 'react-router'
import { adminApi, adminQueries, type ContentKind } from '../../entities/admin/api'
import { failureText } from '../../shared/api/failureText'
import { Button } from '../../shared/ui/Button'
import { Skeleton } from '../../shared/ui/Skeleton'
import { ErrorState, StateMessage } from '../../shared/ui/StateMessage'
import styles from './admin.module.css'

const PAGE_SIZE = 50 // 서버(AdminContentService.PAGE_SIZE)와 같은 값
const TEXT = {
  contests: { title: '공모전', date: '마감', add: '공모전 등록하기' },
  festivals: { title: '축제', date: '시작', add: '축제 등록하기' },
} as const

function ContentList({ kind }: { kind: ContentKind }) {
  const text = TEXT[kind]
  const [input, setInput] = useState('')
  const [q, setQ] = useState('')
  const [page, setPage] = useState(0)
  const queryClient = useQueryClient()
  const query = useQuery(adminQueries.list(kind, q, page))
  const hide = useMutation({
    mutationFn: ({ id, hidden }: { id: number; hidden: boolean }) => adminApi.setHidden(kind, id, hidden),
    onSuccess: () => queryClient.invalidateQueries({ queryKey: ['admin'] }),
  })

  const search = (e: FormEvent) => {
    e.preventDefault()
    setPage(0)
    setQ(input.trim())
  }
  const pages = query.data ? Math.max(1, Math.ceil(query.data.total / PAGE_SIZE)) : 1

  return (
    <div className={styles.stack}>
      <div className={styles.titleRow}>
        <h1 className={styles.title}>{text.title}</h1>
        <Link to={`/admin/${kind}/new`} className={styles.primaryLink}>{text.add}</Link>
      </div>
      <form className={styles.searchRow} onSubmit={search} role="search">
        <label className={styles.srOnly} htmlFor={`${kind}-q`}>이름으로 찾기</label>
        <input id={`${kind}-q`} className={styles.input} value={input} onChange={(e) => setInput(e.target.value)}
          placeholder="이름으로 찾기" />
        <Button type="submit">찾기</Button>
      </form>
      {hide.isError && <p className={styles.error} role="alert">{failureText(hide.error)}</p>}
      {query.isPending && <Skeleton height={320} />}
      {query.isError && <ErrorState error={query.error} onRetry={() => void query.refetch()} subject="목록을" />}
      {query.data && query.data.items.length === 0 && (
        <StateMessage title={q ? '찾는 이름이 없어요' : `등록한 ${text.title}이 없어요`}>
          {q ? '다른 말로 찾아보세요.' : `위의 "${text.add}"로 시작하세요.`}
        </StateMessage>
      )}
      {query.data && query.data.items.length > 0 && (
        <>
          <p className={styles.muted}>모두 {query.data.total.toLocaleString('ko-KR')}건</p>
          <ul className={styles.rows}>
            {query.data.items.map((row) => (
              <li key={row.id} className={styles.row}>
                <div className={styles.rowMain}>
                  <Link to={`/admin/${kind}/${row.id}`} className={styles.rowTitle}>{row.title}</Link>
                  <p className={styles.rowSub}>
                    {text.date} {row.date}{row.sub ? `, ${row.sub}` : ''}
                  </p>
                  <p className={styles.tags}>
                    {row.hidden && <span className={styles.tagWarn}>숨김</span>}
                    {row.sample && <span className={styles.tag}>견본</span>}
                  </p>
                </div>
                <Button onClick={() => hide.mutate({ id: row.id, hidden: !row.hidden })} disabled={hide.isPending}
                  aria-label={`${row.title} ${row.hidden ? '다시 보이기' : '숨기기'}`}>
                  {row.hidden ? '다시 보이기' : '숨기기'}
                </Button>
              </li>
            ))}
          </ul>
          {pages > 1 && (
            <div className={styles.pager}>
              <Button onClick={() => setPage(page - 1)} disabled={page === 0}>앞</Button>
              <span>{page + 1} / {pages}</span>
              <Button onClick={() => setPage(page + 1)} disabled={page + 1 >= pages}>뒤</Button>
            </div>
          )}
        </>
      )}
    </div>
  )
}

export function AdminContestsPage() {
  return <ContentList kind="contests" />
}

export function AdminFestivalsPage() {
  return <ContentList kind="festivals" />
}
