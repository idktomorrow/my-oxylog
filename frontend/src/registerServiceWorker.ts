/** Registers the service worker that makes the app installable on the home screen (built app only). */
export function registerServiceWorker() {
  if (!import.meta.env.PROD || !('serviceWorker' in navigator)) return
  window.addEventListener('load', () => {
    navigator.serviceWorker.register('/sw.js').catch(() => {
      // Not installable without it, but the app itself still works.
    })
  })
}
