import { useMutation } from '@tanstack/react-query'
import { Link, useSearchParams } from 'react-router'
import { publicApi } from '../entities/member/api'
import { failureText } from '../shared/api/failureText'
import { Button } from '../shared/ui/Button'
import styles from './AuthPages.module.css'

/**
 * 알림 메일 아래의 "그만 받기" 주소로 들어오는 화면. 로그인 없이 쓴다.
 * 메일 앱이 주소를 미리 열어 보는 것만으로 꺼지지 않게, 단추를 눌러야 꺼진다.
 */
export function UnsubscribePage() {
  const token = useSearchParams()[0].get('token')
  const unsubscribe = useMutation({ mutationFn: (t: string) => publicApi.unsubscribe(t) })

  return (
    <div className={styles.page}>
      <div className={styles.card}>
        {unsubscribe.isSuccess ? (
          <div role="status">
            <h1 className={styles.title}>이메일 알림을 껐어요</h1>
            <p>이제 찜 알림 메일을 보내지 않아요. 가입 확인이나 비밀번호 재설정 메일은 요청할 때만 가요.</p>
            <p className={styles.links}><Link to="/me">내 정보에서 다시 켜기</Link></p>
          </div>
        ) : !token ? (
          <>
            <h1 className={styles.title}>주소가 올바르지 않아요</h1>
            <p>메일 아래의 주소를 다시 눌러 주세요. 로그인했다면 내 정보에서도 끌 수 있어요.</p>
            <p className={styles.links}><Link to="/me">내 정보로</Link></p>
          </>
        ) : (
          <>
            <h1 className={styles.title}>이메일 알림을 끌까요?</h1>
            <p>찜한 공모전 마감과 축제 시작을 알리는 메일을 더 보내지 않아요. 찜과 계정은 그대로예요.</p>
            {unsubscribe.isError && <p className={styles.error} role="alert">{failureText(unsubscribe.error)}</p>}
            <Button variant="primary" onClick={() => unsubscribe.mutate(token)} disabled={unsubscribe.isPending}>
              {unsubscribe.isPending ? '끄는 중' : '이메일 알림 끄기'}
            </Button>
          </>
        )}
      </div>
    </div>
  )
}
