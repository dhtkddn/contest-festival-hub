// 카카오맵 JavaScript SDK를 필요할 때만 불러온다(내 주변 화면에서만 쓴다).
// 문서: https://apis.map.kakao.com/web/documentation/ (autoload=false + kakao.maps.load)
// 키는 VITE_KAKAO_MAP_KEY(카카오 개발자 콘솔의 JavaScript 키, 사이트 도메인 등록 필요, USER_TODO U5).

interface KakaoLatLng { readonly _brand?: 'LatLng' }
interface KakaoBounds { extend(position: KakaoLatLng): void }
interface KakaoMapInstance { setBounds(bounds: KakaoBounds): void }
export interface KakaoMaps {
  load(callback: () => void): void
  LatLng: new (lat: number, lng: number) => KakaoLatLng
  LatLngBounds: new () => KakaoBounds
  Map: new (container: HTMLElement, options: { center: KakaoLatLng; level: number }) => KakaoMapInstance
  Marker: new (options: { position: KakaoLatLng; title?: string; map?: KakaoMapInstance }) => unknown
}

declare global {
  interface Window { kakao?: { maps: KakaoMaps } }
}

let loading: Promise<KakaoMaps> | undefined

export function kakaoMapKey(): string | undefined {
  return import.meta.env.VITE_KAKAO_MAP_KEY || undefined
}

/** 키가 없거나 스크립트를 못 받으면 거절한다. 부르는 쪽은 지도 없이 목록만 보여 준다. */
export function loadKakaoMaps(): Promise<KakaoMaps> {
  const key = kakaoMapKey()
  if (!key) return Promise.reject(new Error('카카오맵 키가 없습니다'))
  loading ??= new Promise<KakaoMaps>((resolve, reject) => {
    const script = document.createElement('script')
    script.src = `https://dapi.kakao.com/v2/maps/sdk.js?appkey=${encodeURIComponent(key)}&autoload=false`
    script.async = true
    script.onload = () => {
      const maps = window.kakao?.maps
      if (!maps) return reject(new Error('카카오맵을 불러오지 못했습니다'))
      maps.load(() => resolve(maps))
    }
    script.onerror = () => {
      loading = undefined // 다음에 다시 시도할 수 있게
      reject(new Error('카카오맵을 불러오지 못했습니다'))
    }
    document.head.append(script)
  })
  return loading
}
