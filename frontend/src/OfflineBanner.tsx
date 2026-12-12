import { useSyncExternalStore } from 'react'

function subscribe(onChange: () => void) {
  window.addEventListener('online', onChange)
  window.addEventListener('offline', onChange)
  return () => {
    window.removeEventListener('online', onChange)
    window.removeEventListener('offline', onChange)
  }
}

/** Shown at the top of every screen while the phone has no internet. */
export function OfflineBanner() {
  const online = useSyncExternalStore(subscribe, () => navigator.onLine)
  if (online) return null
  return (
    <div className="offline-banner" role="alert">
      <strong>인터넷 연결을 확인해 주세요</strong>
      <span>인터넷이 다시 되면 기록을 저장하고 볼 수 있어요.</span>
    </div>
  )
}
