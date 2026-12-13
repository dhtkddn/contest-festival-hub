import { useState } from 'react'

/** 화면을 여는 시점의 한국 연도. 날짜에 연도를 붙일지 정할 때만 쓴다. */
export function useCurrentYear(): number {
  const [year] = useState(() => Number(new Intl.DateTimeFormat('en', { timeZone: 'Asia/Seoul', year: 'numeric' }).format(new Date())))
  return year
}
