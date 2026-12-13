import { afterEach, expect, it, vi } from 'vitest'

vi.mock('@capacitor/core', () => ({ Capacitor: { isNativePlatform: () => true } }))

import { flush, setTrackingEnabled, track } from './track'

afterEach(() => {
  setTrackingEnabled(false)
  vi.unstubAllGlobals()
})

it('앱에서는 sendBeacon을 쓰지 않고 fetch로 보낸다(앱의 sendBeacon은 다른 주소로 못 나간다)', () => {
  const beacon = vi.fn(() => true)
  const fetchMock = vi.fn(async () => new Response(null, { status: 204 }))
  vi.stubGlobal('navigator', { ...navigator, sendBeacon: beacon })
  vi.stubGlobal('fetch', fetchMock)
  setTrackingEnabled(true)

  track('FILTER_APPLY')
  flush()

  expect(beacon).not.toHaveBeenCalled()
  expect(fetchMock).toHaveBeenCalledTimes(1)
})
