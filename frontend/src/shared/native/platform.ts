import { Capacitor } from '@capacitor/core'

/** Android 앱(Capacitor) 안에서 돌고 있는지. 웹 브라우저에서는 false. */
export function isNativeApp(): boolean {
  return Capacitor.isNativePlatform()
}
