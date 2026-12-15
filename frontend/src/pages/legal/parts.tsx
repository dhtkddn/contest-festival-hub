import { useContext, type ReactNode } from 'react'
import { Link } from 'react-router'
import { OPERATOR } from '../../shared/config/operator'
import styles from '../LegalPage.module.css'
import { LegalEmbedded } from './embedded'

export function Section({ title, children }: { title: string; children: ReactNode }) {
  const Heading = useContext(LegalEmbedded) ? 'h3' : 'h2'
  return (
    <section className={styles.section}>
      <Heading>{title}</Heading>
      {children}
    </section>
  )
}

export function Table({ caption, head, rows }: { caption: string; head: string[]; rows: ReactNode[][] }) {
  return (
    <div className={styles.tableWrap} role="region" aria-label={`${caption} 표`} tabIndex={0}>
      <table className={styles.table}>
        <caption>{caption}</caption>
        <thead>
          <tr>{head.map((h) => <th key={h} scope="col">{h}</th>)}</tr>
        </thead>
        <tbody>
          {rows.map((row, i) => (
            <tr key={i}>{row.map((cell, j) => (j === 0 ? <th key={j} scope="row">{cell}</th> : <td key={j}>{cell}</td>))}</tr>
          ))}
        </tbody>
      </table>
    </div>
  )
}

export const ContactLink = () => <a href={`mailto:${OPERATOR.email}`}>{OPERATOR.email}</a>

/** 서비스 안의 다른 화면으로 가는 주소. 가입 화면 안에서는 적던 내용이 사라지지 않게 새 창으로 연다. */
export function InnerLink({ to, children }: { to: string; children: ReactNode }) {
  const embedded = useContext(LegalEmbedded)
  return <Link to={to} target={embedded ? '_blank' : undefined}>{children}</Link>
}
