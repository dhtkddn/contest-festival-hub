import type { ReactNode } from 'react'
import { ApiError } from '../api/client'
import { Button } from './Button'
import styles from './StateMessage.module.css'

/** 결과 없음, 오류, 끊김 같은 상태 화면의 공통 모양. 제목은 무슨 일인지, 본문은 다음에 할 일. */
export function StateMessage({ title, children, action }: { title: string; children?: ReactNode; action?: ReactNode }) {
  return (
    <div className={styles.box} role="status">
      <p className={styles.title}>{title}</p>
      {children && <p className={styles.body}>{children}</p>}
      {action && <div className={styles.action}>{action}</div>}
    </div>
  )
}

/** @param subject 무엇을 못 불러왔는지(공고, 축제) */
export function ErrorState({ error, onRetry, subject = '공고' }: { error: unknown; onRetry?: () => void; subject?: string }) {
  const offline = typeof navigator !== 'undefined' && navigator.onLine === false
  const title = offline ? '인터넷에 연결되어 있지 않아요' : `${subject}를 불러오지 못했어요`
  return (
    <StateMessage
      title={title}
      action={onRetry && <Button onClick={onRetry}>다시 불러오기</Button>}
    >
      {errorHint(error, offline)}
    </StateMessage>
  )
}

/** 4xx는 서버가 준 설명을 그대로 보여 주고(사용자가 고칠 수 있는 일), 그 밖에는 다시 시도를 권한다. */
function errorHint(error: unknown, offline: boolean): string {
  if (offline) return '연결을 확인한 뒤 다시 시도해 주세요.'
  if (error instanceof ApiError && error.status < 500 && error.detail) return error.detail
  return '잠시 후 다시 시도해 주세요.'
}
