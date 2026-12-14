import { useEffect, useRef } from 'react'

/*
 * The app has no URLs per screen, so the phone's own back button (Android's back key or swipe)
 * would leave the app. While a screen that can go back is showing, one extra history entry is kept;
 * the phone's back consumes it, and the screen showing on top goes back instead.
 */

type Handler = { current: () => void }

const handlers: Handler[] = []
let guarded = false
let skipNextPop = false
let syncScheduled = false

function sync() {
  if (handlers.length > 0 && !guarded) {
    history.pushState({ oxylogBack: true }, '')
    guarded = true
  } else if (handlers.length === 0 && guarded) {
    // Went back with the on-screen button: drop the extra entry so it doesn't linger.
    guarded = false
    skipNextPop = true
    history.back()
  }
}

/** After React has finished swapping screens, so handlers says what is showing now. */
function scheduleSync() {
  if (syncScheduled) return
  syncScheduled = true
  setTimeout(() => {
    syncScheduled = false
    sync()
  }, 0)
}

window.addEventListener('popstate', () => {
  if (skipNextPop) {
    skipNextPop = false
    return
  }
  guarded = false
  handlers[handlers.length - 1]?.current()
  scheduleSync()
})

/** The phone's back button runs onBack while this screen is showing (the latest one wins). */
export function useBackHandler(onBack: () => void) {
  const latest = useRef(onBack)
  useEffect(() => {
    latest.current = onBack
  })
  useEffect(() => {
    const handler: Handler = { current: () => latest.current() }
    handlers.push(handler)
    scheduleSync()
    return () => {
      handlers.splice(handlers.indexOf(handler), 1)
      scheduleSync()
    }
  }, [])
}
