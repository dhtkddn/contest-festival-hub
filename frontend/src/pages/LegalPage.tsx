import type { ReactNode } from 'react'
import { LEGAL_EFFECTIVE_DATE } from '../shared/config/operator'
import { PrivacyBody } from './legal/PrivacyBody'
import { TermsBody } from './legal/TermsBody'
import styles from './LegalPage.module.css'
import pageStyles from './MyPages.module.css'

/** 이용약관·개인정보 처리방침. 본문은 `legal/`에 있고, 바꾼 까닭과 확인한 것은 `docs/legal/README.md`에 적는다. */
function LegalPage({ title, children }: { title: string; children: ReactNode }) {
  return (
    <div className={pageStyles.page}>
      <h1 className={pageStyles.title}>{title}</h1>
      <article className={styles.doc}>
        <p className={styles.effective}>시행일: {LEGAL_EFFECTIVE_DATE}</p>
        {children}
      </article>
    </div>
  )
}

export const TermsPage = () => <LegalPage title="이용약관"><TermsBody /></LegalPage>
export const PrivacyPage = () => <LegalPage title="개인정보 처리방침"><PrivacyBody /></LegalPage>
