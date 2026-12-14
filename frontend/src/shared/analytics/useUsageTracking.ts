import { useEffect, useRef } from 'react'
import { useLocation } from 'react-router'
import { landingEvent, outboundEvent, type Place, routeEvent } from './routeEvents'
import { flush, track } from './track'

/** 화면 이동과 바깥 링크 누름을 기록한다. 화면 틀(Layout)에서 한 번만 쓴다. */
export function useUsageTracking() {
  const { pathname, search } = useLocation()
  const previous = useRef<Place | undefined>(undefined)

  useEffect(() => {
    const landing = landingEvent(previous.current, { pathname, search })
    if (landing) track(landing.type, landing.props)
    const hit = routeEvent(previous.current, { pathname, search })
    if (hit) track(hit.type, hit.props)
    previous.current = { pathname, search }
  }, [pathname, search])

  useEffect(() => {
    const onClick = (e: MouseEvent) => {
      const link = e.target instanceof Element ? e.target.closest('a[href]') : null
      if (!(link instanceof HTMLAnchorElement) || link.origin === location.origin || !link.protocol.startsWith('http')) return
      const hit = outboundEvent(location.pathname)
      track(hit.type, hit.props)
    }
    const onHide = () => flush()
    document.addEventListener('click', onClick)
    globalThis.addEventListener('pagehide', onHide)
    return () => {
      document.removeEventListener('click', onClick)
      globalThis.removeEventListener('pagehide', onHide)
    }
  }, [])
}
