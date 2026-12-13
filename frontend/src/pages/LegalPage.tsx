import styles from './MyPages.module.css'

/**
 * 이용약관·개인정보 처리방침 자리. 본문은 지어내지 않는다: 출시 전(9단계) 운영자가 확정한 글을 넣는다.
 */
export function LegalPage({ title }: { title: string }) {
  return (
    <div className={styles.page}>
      <h1 className={styles.title}>{title}</h1>
      <div className={styles.card}>
        <p>{title} 본문은 정식 출시 전에 이 자리에 올라와요. 지금은 개발 중인 화면이에요.</p>
      </div>
    </div>
  )
}

export const TermsPage = () => <LegalPage title="이용약관" />
export const PrivacyPage = () => <LegalPage title="개인정보 처리방침" />
