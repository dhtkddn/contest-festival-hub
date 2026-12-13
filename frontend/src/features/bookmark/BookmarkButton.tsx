import { useMutation, useQuery, useQueryClient } from '@tanstack/react-query'
import { useState } from 'react'
import { type BookmarkType, meApi, meQueries } from '../../entities/member/api'
import { useSession } from '../../shared/auth/session'
import { askPushAfterBookmark } from '../../shared/native/push'
import { Button } from '../../shared/ui/Button'
import { GuardianNote } from '../auth/GuardianNote'
import { LoginLink } from '../auth/RequireMember'
import styles from './BookmarkButton.module.css'

/**
 * 찜 버튼. 누르면 바로 표시를 바꾸고(낙관적 갱신) 실패하면 되돌린다.
 * 비회원이 누르면 로그인 안내를 그 자리에 펼친다.
 */
export function BookmarkButton({ type, id }: { type: BookmarkType; id: number }) {
  const status = useSession()
  const client = useQueryClient()
  const [askLogin, setAskLogin] = useState(false)
  const idsKey = meQueries.bookmarkIds().queryKey
  const ids = useQuery({ ...meQueries.bookmarkIds(), enabled: status === 'member' })
  const field = type === 'contests' ? 'contestIds' : 'festivalIds'
  const on = status === 'member' && (ids.data?.[field].includes(id) ?? false)

  const toggle = useMutation({
    mutationFn: (next: boolean) => meApi.setBookmark(type, id, next),
    onMutate: async (next) => {
      await client.cancelQueries({ queryKey: idsKey })
      const previous = client.getQueryData(idsKey)
      client.setQueryData(idsKey, (old) => old && {
        ...old,
        [field]: next ? [id, ...old[field].filter((x) => x !== id)] : old[field].filter((x) => x !== id),
      })
      return { previous }
    },
    onError: (_error, _next, context) => client.setQueryData(idsKey, context?.previous),
    // 앱: 알림 권한은 처음 찜했을 때 묻는다(브리프 10절). 웹에서는 아무 일도 없다
    onSuccess: (_data, next) => {
      if (next) void askPushAfterBookmark().catch(() => undefined)
    },
    // 찜 목록과 내 달력도 다시 받게 한다
    onSettled: () => client.invalidateQueries({ queryKey: ['me'] }),
  })

  if (status !== 'member') {
    return (
      <div className={styles.wrap}>
        <Button block aria-expanded={askLogin} onClick={() => setAskLogin((v) => !v)} disabled={status === 'loading'}>
          <Heart on={false} /> 찜하기
        </Button>
        {askLogin && (
          <div className={styles.ask} role="status">
            <p>찜하고 마감 알림을 받으려면 로그인이 필요해요.</p>
            <LoginLink />
            <GuardianNote />
          </div>
        )}
      </div>
    )
  }
  return (
    <div className={styles.wrap}>
      <Button block aria-pressed={on} disabled={ids.isPending} onClick={() => toggle.mutate(!on)}>
        <Heart on={on} /> {on ? '찜했어요' : '찜하기'}
      </Button>
      {toggle.isError && <p className={styles.error} role="alert">찜을 바꾸지 못했어요. 잠시 후 다시 눌러 주세요.</p>}
    </div>
  )
}

function Heart({ on }: { on: boolean }) {
  return (
    <svg aria-hidden="true" width="20" height="20" viewBox="0 0 24 24" className={on ? styles.heartOn : styles.heart}>
      <path d="M12 20s-7-4.4-7-10a4 4 0 017-2.6A4 4 0 0119 10c0 5.6-7 10-7 10z" strokeWidth="1.8" strokeLinejoin="round" />
    </svg>
  )
}
