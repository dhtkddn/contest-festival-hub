import styles from './auth.module.css'

/** 만 14세 미만 안내(ADR-0005). 가입 화면, 로그인 안내, 비회원 내 정보에 같은 문구를 쓴다. */
export function GuardianNote() {
  return (
    <p className={styles.note}>
      만 14세 미만은 가입 없이 찾아보기만 할 수 있어요. 보호자가 가입한 뒤 내 정보에서 학교급을 자녀에 맞게 정하면,
      자녀에게 맞는 공모전을 찜하고 마감 알림을 받을 수 있어요.
    </p>
  )
}
