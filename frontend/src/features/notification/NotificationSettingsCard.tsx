import { useMutation, useQuery, useQueryClient } from '@tanstack/react-query'
import { useState } from 'react'
import { meApi, meQueries, type NotificationSettings } from '../../entities/member/api'
import { failureText } from '../../shared/api/failureText'
import { track } from '../../shared/analytics/track'
import { Button } from '../../shared/ui/Button'
import { ToggleChip } from '../../shared/ui/Chip'
import { Skeleton } from '../../shared/ui/Skeleton'
import styles from '../../pages/MyPages.module.css'

const CONTEST_TIMINGS = [
  { key: 'd7', label: '7일 전' },
  { key: 'd3', label: '3일 전' },
  { key: 'd1', label: '하루 전' },
  { key: 'd0', label: '마감 당일' },
] as const

/** 내 정보의 알림 설정. 찜한 공모전의 접수 마감과 찜한 축제의 시작 전날을 알려 준다. */
export function NotificationSettingsCard() {
  const settings = useQuery(meQueries.notificationSettings())
  return (
    <section className={styles.card} aria-labelledby="notify-title">
      <h2 id="notify-title" className={styles.h2}>알림</h2>
      {settings.isPending ? <Skeleton height={120} />
        : settings.isError ? <p className={styles.error} role="alert">{failureText(settings.error)}</p>
        : <Form initial={settings.data} />}
    </section>
  )
}

function Form({ initial }: { initial: NotificationSettings }) {
  const client = useQueryClient()
  const [value, setValue] = useState(initial)
  const save = useMutation({
    mutationFn: () => meApi.saveNotificationSettings(value),
    onSuccess: (saved) => {
      client.setQueryData(meQueries.notificationSettings().queryKey, saved)
      track('NOTIFICATION_SETTING', { email: saved.emailEnabled ? 'on' : 'off', push: saved.pushEnabled ? 'on' : 'off' })
    },
  })
  const flip = (key: keyof NotificationSettings) => {
    save.reset()
    setValue({ ...value, [key]: !value[key] })
  }

  return (
    <>
      <p className={styles.hint}>찜한 일정을 아침 9시에 알려 드려요. 하루에 여러 건이어도 한 번에 모아서 보내요.</p>
      <fieldset className={styles.group}>
        <legend className={styles.legend}>받는 방법</legend>
        <div className={styles.chips}>
          <ToggleChip label="이메일" selected={value.emailEnabled} onToggle={() => flip('emailEnabled')} />
          <ToggleChip label="앱 푸시" selected={value.pushEnabled} onToggle={() => flip('pushEnabled')} />
        </div>
        <p className={styles.hint}>앱 푸시는 Android 앱에서만 받을 수 있어요. iPhone이나 웹에서는 이메일로 받아 주세요.</p>
      </fieldset>
      <fieldset className={styles.group}>
        <legend className={styles.legend}>공모전 접수 마감</legend>
        <div className={styles.chips}>
          {CONTEST_TIMINGS.map((t) => (
            <ToggleChip key={t.key} label={t.label} selected={value[t.key]} onToggle={() => flip(t.key)} />
          ))}
        </div>
      </fieldset>
      <fieldset className={styles.group}>
        <legend className={styles.legend}>축제</legend>
        <div className={styles.chips}>
          <ToggleChip label="시작 전날" selected={value.festivalEve} onToggle={() => flip('festivalEve')} />
        </div>
      </fieldset>
      {save.isError && <p className={styles.error} role="alert">{failureText(save.error)}</p>}
      <div className={styles.actions}>
        <Button variant="primary" onClick={() => save.mutate()} disabled={save.isPending}>
          {save.isPending ? '저장하는 중' : '알림 설정 저장하기'}
        </Button>
        {save.isSuccess && <span className={styles.saved} role="status">저장했어요</span>}
      </div>
    </>
  )
}
