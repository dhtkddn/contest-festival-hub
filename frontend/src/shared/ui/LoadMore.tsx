import { useEffect, useRef } from 'react'
import { Button } from './Button'
import styles from './LoadMore.module.css'

/**
 * 화면 끝에 닿으면 다음 쪽을 불러온다. 버튼도 남겨 두어 키보드·낭독기로도 넘길 수 있다.
 * 실패한 뒤에는 자동으로 다시 부르지 않는다(끝없이 요청하지 않도록). 그때는 "다시 불러오기"를 눌러야 한다.
 */
export function LoadMore({ loading, auto, onLoad }: { loading: boolean; auto: boolean; onLoad: () => void }) {
  const ref = useRef<HTMLDivElement>(null)
  const load = useRef(onLoad)
  useEffect(() => {
    load.current = onLoad
  })
  useEffect(() => {
    const el = ref.current
    if (!el || !auto || loading || typeof IntersectionObserver === 'undefined') return
    const io = new IntersectionObserver((entries) => {
      if (entries.some((e) => e.isIntersecting)) load.current()
    }, { rootMargin: '200px' })
    io.observe(el)
    return () => io.disconnect()
  }, [auto, loading])
  return (
    <div ref={ref} className={styles.more}>
      <Button onClick={onLoad} disabled={loading}>{loading ? '불러오는 중이에요' : '더 보기'}</Button>
    </div>
  )
}
