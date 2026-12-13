import { useState } from 'react'
import styles from './SearchBox.module.css'

/** 공모전 이름·주최 기관 검색 칸. 검색어가 바뀌면 key로 다시 만들어 입력 칸을 맞춘다. */
export function SearchBox({ initial, onSearch }: { initial: string; onSearch: (q: string) => void }) {
  const [value, setValue] = useState(initial)
  return (
    <form role="search" className={styles.search} onSubmit={(e) => { e.preventDefault(); onSearch(value.trim()) }}>
      <label htmlFor="contest-q" className="visually-hidden">공모전 이름이나 주최 기관 검색</label>
      <input id="contest-q" type="search" value={value} placeholder="공모전 이름, 주최 기관" enterKeyHint="search"
        onChange={(e) => setValue(e.target.value)} />
      <button type="submit" className={styles.searchButton} aria-label="검색">
        <svg aria-hidden="true" width="20" height="20" viewBox="0 0 20 20">
          <circle cx="9" cy="9" r="5.5" fill="none" stroke="currentColor" strokeWidth="1.8" />
          <path d="M13 13l4 4" stroke="currentColor" strokeWidth="1.8" strokeLinecap="round" />
        </svg>
      </button>
    </form>
  )
}
