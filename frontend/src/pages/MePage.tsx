import { useMutation, useQuery, useQueryClient } from '@tanstack/react-query'
import { type FormEvent, useState } from 'react'
import { Link, useNavigate } from 'react-router'
import { SCHOOL_LEVELS, type SchoolLevel } from '../entities/contest/filters'
import { SCHOOL_LEVEL_LABEL } from '../entities/contest/labels'
import { contestQueries } from '../entities/contest/queries'
import { useMyLevel } from '../entities/contest/useMyLevel'
import { festivalQueries } from '../entities/festival/queries'
import { authApi, type Me, meApi, meQueries } from '../entities/member/api'
import { RequireMember } from '../features/auth/RequireMember'
import { NotificationSettingsCard } from '../features/notification/NotificationSettingsCard'
import { failureText } from '../shared/api/failureText'
import { Button } from '../shared/ui/Button'
import { ToggleChip } from '../shared/ui/Chip'
import { Skeleton } from '../shared/ui/Skeleton'
import { ErrorState } from '../shared/ui/StateMessage'
import { TextField } from '../shared/ui/TextField'
import styles from './MyPages.module.css'

export function MePage() {
  return (
    <div className={styles.page}>
      <h1 className={styles.title}>내 정보</h1>
      <RequireMember what="찜과 내 달력을 쓰려면">
        <Member />
      </RequireMember>
    </div>
  )
}

function Member() {
  const profile = useQuery(meQueries.profile())
  const navigate = useNavigate()
  const logout = useMutation({ mutationFn: authApi.logout, onSuccess: () => navigate('/') })

  if (profile.isPending) return <div className={styles.card} aria-busy="true"><Skeleton height={160} /></div>
  if (profile.isError) return <ErrorState error={profile.error} onRetry={() => profile.refetch()} subject="내 정보를" />
  const me = profile.data

  return (
    <>
      <section className={styles.card} aria-label="계정">
        <p className={styles.email}>{me.email}</p>
        <nav className={styles.shortcuts} aria-label="내 메뉴">
          <Link to="/me/bookmarks" className={styles.shortcut}>찜 목록</Link>
          <Link to="/me/calendar" className={styles.shortcut}>내 달력</Link>
        </nav>
      </section>
      <ProfileForm me={me} />
      <NotificationSettingsCard />
      <section className={styles.card} aria-labelledby="account-title">
        <h2 id="account-title" className={styles.h2}>계정</h2>
        <div className={styles.actions}>
          <Button onClick={() => logout.mutate()} disabled={logout.isPending}>로그아웃</Button>
          <Link to="/password-reset" className={styles.more}>비밀번호 바꾸기</Link>
        </div>
        <Withdraw />
      </section>
    </>
  )
}

function ProfileForm({ me }: { me: Me }) {
  const client = useQueryClient()
  const categories = useQuery(contestQueries.categories())
  const regions = useQuery(festivalQueries.regions())
  const [, setLocalLevel] = useMyLevel()
  const [nickname, setNickname] = useState(me.nickname ?? '')
  const [level, setLevel] = useState<SchoolLevel | null>(me.schoolLevel)
  const [categoryIds, setCategoryIds] = useState<number[]>(me.interestCategoryIds)
  const [regionCodes, setRegionCodes] = useState<string[]>(me.interestRegionCodes)
  const save = useMutation({
    mutationFn: () => meApi.update({
      nickname: nickname.trim() || null, schoolLevel: level, interestCategoryIds: categoryIds, interestRegionCodes: regionCodes,
    }),
    onSuccess: (saved) => {
      client.setQueryData(meQueries.profile().queryKey, saved)
      setNickname(saved.nickname ?? '') // 서버가 다듬은 값(앞뒤 공백 제거)으로 맞춘다
      setLocalLevel(saved.schoolLevel) // 홈의 "누구를 위한 공모전"도 같은 학교급으로 맞춘다
    },
  })
  const toggle = <T,>(list: T[], value: T) => (list.includes(value) ? list.filter((v) => v !== value) : [...list, value])
  const submit = (e: FormEvent) => {
    e.preventDefault()
    save.mutate()
  }

  return (
    <form className={styles.card} onSubmit={submit} aria-labelledby="profile-title">
      <h2 id="profile-title" className={styles.h2}>맞춤 설정</h2>
      <TextField label="닉네임" maxLength={12} autoComplete="nickname" hint="2~12자. 비워 두어도 돼요."
        value={nickname} onChange={(e) => setNickname(e.target.value)} />
      <fieldset className={styles.group}>
        <legend className={styles.legend}>학교급</legend>
        <div className={styles.chips}>
          {SCHOOL_LEVELS.map((l) => (
            <ToggleChip key={l} label={SCHOOL_LEVEL_LABEL[l]} selected={level === l} onToggle={() => setLevel(level === l ? null : l)} />
          ))}
        </div>
        <p className={styles.hint}>보호자라면 자녀의 학교급을 골라 주세요. 홈에서 그 학교급의 공모전을 먼저 보여 줘요.</p>
      </fieldset>
      <fieldset className={styles.group}>
        <legend className={styles.legend}>관심 분야</legend>
        <div className={styles.chips}>
          {(categories.data ?? []).map((c) => (
            <ToggleChip key={c.id} label={c.name} selected={categoryIds.includes(c.id)}
              onToggle={() => setCategoryIds(toggle(categoryIds, c.id))} />
          ))}
        </div>
      </fieldset>
      <fieldset className={styles.group}>
        <legend className={styles.legend}>관심 지역</legend>
        <div className={styles.chips}>
          {(regions.data ?? []).map((r) => (
            <ToggleChip key={r.code} label={r.shortName ?? r.name} selected={regionCodes.includes(r.code)}
              onToggle={() => setRegionCodes(toggle(regionCodes, r.code))} />
          ))}
        </div>
      </fieldset>
      {save.isError && <p className={styles.error} role="alert">{failureText(save.error)}</p>}
      <div className={styles.actions}>
        <Button type="submit" variant="primary" disabled={save.isPending}>{save.isPending ? '저장하는 중' : '저장하기'}</Button>
        {save.isSuccess && <span className={styles.saved} role="status">저장했어요</span>}
      </div>
    </form>
  )
}

/** 탈퇴. 되돌릴 수 없어서 한 번 펼치고, 비밀번호를 다시 넣어야 한다. */
function Withdraw() {
  const navigate = useNavigate()
  const [open, setOpen] = useState(false)
  const [password, setPassword] = useState('')
  const withdraw = useMutation({ mutationFn: () => meApi.withdraw(password), onSuccess: () => navigate('/') })
  const submit = (e: FormEvent) => {
    e.preventDefault()
    withdraw.mutate()
  }

  if (!open) return <div><Button variant="text" className={styles.danger} onClick={() => setOpen(true)}>탈퇴하기</Button></div>
  return (
    <form className={styles.group} onSubmit={submit}>
      <p className={styles.hint}>탈퇴하면 이메일, 맞춤 설정, 찜이 바로 지워지고 되돌릴 수 없어요.</p>
      <TextField label="비밀번호 확인" type="password" autoComplete="current-password" required
        value={password} onChange={(e) => setPassword(e.target.value)} />
      {withdraw.isError && <p className={styles.error} role="alert">{failureText(withdraw.error)}</p>}
      <div className={styles.actions}>
        <Button type="submit" className={styles.danger} disabled={withdraw.isPending || !password}>
          {withdraw.isPending ? '탈퇴하는 중' : '탈퇴하고 내 정보 지우기'}
        </Button>
        <Button variant="text" onClick={() => setOpen(false)}>그만두기</Button>
      </div>
    </form>
  )
}
