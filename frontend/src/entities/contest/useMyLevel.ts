import { useCallback, useState } from 'react'
import { SCHOOL_LEVELS, type SchoolLevel } from './filters'

const KEY = 'yeollimpyo.level'

/** 홈에서 고른 학교급. 로그인 전이라 이 기기에만 저장한다(개인정보 아님). */
export function useMyLevel(): [SchoolLevel | null, (level: SchoolLevel | null) => void] {
  const [level, setLevel] = useState<SchoolLevel | null>(() => readMyLevel())
  const save = useCallback((next: SchoolLevel | null) => {
    setLevel(next)
    try {
      if (next) localStorage.setItem(KEY, next)
      else localStorage.removeItem(KEY)
    } catch {
      // 저장소를 못 쓰는 환경(사생활 보호 모드)에서는 이번 방문에만 기억한다
    }
  }, [])
  return [level, save]
}

/** 저장해 둔 학교급. 화면 밖(첫 요청 미리 보내기)에서도 쓴다 */
export function readMyLevel(): SchoolLevel | null {
  try {
    const v = localStorage.getItem(KEY)
    return (SCHOOL_LEVELS as readonly string[]).includes(v ?? '') ? (v as SchoolLevel) : null
  } catch {
    return null
  }
}
