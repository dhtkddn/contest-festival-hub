import { useEffect, useRef } from 'react'

/** 요소가 화면에 처음 절반 이상 보였을 때 한 번 알린다(일정표를 실제로 봤는지 세는 데 쓴다). */
export function useSeen<T extends Element>(onSeen: () => void) {
  const ref = useRef<T>(null)
  const callback = useRef(onSeen)
  useEffect(() => {
    callback.current = onSeen
  })

  useEffect(() => {
    const element = ref.current
    if (!element || typeof IntersectionObserver === 'undefined') return
    const observer = new IntersectionObserver((entries) => {
      if (entries.some((e) => e.isIntersecting)) {
        observer.disconnect()
        callback.current()
      }
    }, { threshold: 0.5 })
    observer.observe(element)
    return () => observer.disconnect()
  }, [])
  return ref
}
