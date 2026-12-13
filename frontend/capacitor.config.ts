import type { CapacitorConfig } from '@capacitor/cli'

// Android 앱 설정(ADR-0023). 웹 빌드(dist)를 그대로 앱에 담는다.
const config: CapacitorConfig = {
  appId: 'kr.yeollimpyo.app',
  appName: '열림표',
  webDir: 'dist',
  android: {
    path: '../mobile/android',
  },
  plugins: {
    // 앱 화면의 주소는 https://localhost라서 서버와 주소가 다르다. 요청을 기기의 HTTP 기능으로 보내면
    // 리프레시 쿠키(HttpOnly, SameSite=Strict)가 기기 쿠키 저장소에 들어가고 다시 실려 나간다.
    CapacitorHttp: { enabled: true },
    CapacitorCookies: { enabled: true },
    PushNotifications: { presentationOptions: ['badge', 'sound', 'alert'] },
  },
}

export default config
