// Service worker: makes the app installable and lets the app screen open without internet.
//
// It keeps ONLY the app's own files (the page, scripts, styles, icons) so the screen can show
// "인터넷 연결을 확인해 주세요" when offline. It never stores anything under /api/ — measurements,
// photos and login stay on the server and always come straight from the network.

const CACHE = 'oxylog-shell-v1'
const SHELL = '/'

self.addEventListener('install', (event) => {
  event.waitUntil(
    caches.open(CACHE).then((cache) => cache.add(SHELL)).catch(() => {}).then(() => self.skipWaiting()),
  )
})

self.addEventListener('activate', (event) => {
  event.waitUntil(
    caches
      .keys()
      .then((keys) => Promise.all(keys.filter((k) => k !== CACHE).map((k) => caches.delete(k))))
      .then(() => self.clients.claim()),
  )
})

function isAppFile(url) {
  return (
    url.pathname.startsWith('/assets/') ||
    /^\/(favicon\.svg|icon-[\w-]+\.png|apple-touch-icon\.png|manifest\.webmanifest)$/.test(url.pathname)
  )
}

self.addEventListener('fetch', (event) => {
  const request = event.request
  const url = new URL(request.url)
  if (request.method !== 'GET' || url.origin !== self.location.origin) return
  if (url.pathname.startsWith('/api/')) return // health data and login: network only, never cached

  if (request.mode === 'navigate') {
    // Network first; when offline, open the cached app screen.
    event.respondWith(
      fetch(request)
        .then((response) => {
          if (response.ok) {
            const copy = response.clone()
            caches.open(CACHE).then((cache) => cache.put(SHELL, copy))
          }
          return response
        })
        .catch(() => caches.match(SHELL).then((cached) => cached || Response.error())),
    )
    return
  }

  if (isAppFile(url)) {
    // Network first, keep a copy for offline.
    event.respondWith(
      fetch(request)
        .then((response) => {
          if (response.ok) {
            const copy = response.clone()
            caches.open(CACHE).then((cache) => cache.put(request, copy))
          }
          return response
        })
        .catch(() => caches.match(request).then((cached) => cached || Response.error())),
    )
  }
})

// 기록 알림 (reminders): the server sends a push message; show it as a notification.
self.addEventListener('push', (event) => {
  let message = { title: '산소일기', body: '산소를 잴 시간이에요.' }
  try {
    if (event.data) message = { ...message, ...event.data.json() }
  } catch {
    // not JSON: keep the default text
  }
  event.waitUntil(
    self.registration.showNotification(message.title, {
      body: message.body,
      icon: '/icon-192.png',
      badge: '/icon-192.png',
      tag: 'oxylog-reminder', // a new reminder replaces an old one still showing
      renotify: true,
    }),
  )
})

// Tapping the notification opens the app (or brings it to the front).
self.addEventListener('notificationclick', (event) => {
  event.notification.close()
  event.waitUntil(
    self.clients.matchAll({ type: 'window', includeUncontrolled: true }).then((windows) => {
      const open = windows.find((w) => new URL(w.url).origin === self.location.origin)
      return open ? open.focus() : self.clients.openWindow('/')
    }),
  )
})
