/** 기록 알림: the times (server) and this phone's notification subscription (browser + server). */

export type ReminderSettings = { times: string[]; publicKey: string }

export type Result<T = void> = { ok: true; value: T } | { ok: false; message: string }

const NETWORK_ERROR = '인터넷 연결을 확인한 뒤 다시 해 주세요.'

async function call<T>(url: string, init: RequestInit, fallback: string): Promise<Result<T>> {
  let res: Response
  try {
    res = await fetch(url, init)
  } catch {
    return { ok: false, message: NETWORK_ERROR }
  }
  const body = await res.json().catch(() => null)
  if (res.ok) return { ok: true, value: body as T }
  return { ok: false, message: body?.message ?? fallback }
}

const json = (method: string, body: unknown): RequestInit => ({
  method,
  headers: { 'Content-Type': 'application/json' },
  body: JSON.stringify(body),
})

export function fetchReminderSettings() {
  return call<ReminderSettings>('/api/reminders', {}, '알림 설정을 불러오지 못했어요.')
}

export function saveReminderTimes(times: string[]) {
  return call<ReminderSettings>('/api/reminders', json('PUT', { times }), '알림 시간을 저장하지 못했어요.')
}

export function sendTestReminder() {
  return call<{ sent: number }>('/api/reminders/test', { method: 'POST' }, '시험 알림을 보내지 못했어요.')
}

/** Whether this browser can get notifications from the app at all (the installed app can). */
export function notificationsSupported(): boolean {
  return 'serviceWorker' in navigator && 'PushManager' in window && 'Notification' in window
}

async function registration(): Promise<ServiceWorkerRegistration | undefined> {
  return navigator.serviceWorker.getRegistration('/')
}

/** This phone's subscription, if reminders are on here. */
export async function currentSubscription(): Promise<PushSubscription | null> {
  if (!notificationsSupported()) return null
  const reg = await registration()
  return (await reg?.pushManager.getSubscription()) ?? null
}

export type TurnOnResult = { ok: true } | { ok: false; reason: 'denied' | 'unavailable' | 'error'; message?: string }

export async function turnOnHere(publicKey: string): Promise<TurnOnResult> {
  const reg = notificationsSupported() ? await registration() : undefined
  if (!reg) return { ok: false, reason: 'unavailable' }
  const permission = await Notification.requestPermission()
  if (permission !== 'granted') return { ok: false, reason: 'denied' }
  let subscription: PushSubscription
  try {
    subscription = await reg.pushManager.subscribe({
      userVisibleOnly: true,
      applicationServerKey: fromBase64Url(publicKey),
    })
  } catch {
    return { ok: false, reason: 'error' }
  }
  const saved = await call('/api/push-subscriptions', json('POST', subscription.toJSON()), '알림을 켜지 못했어요.')
  if (!saved.ok) {
    await subscription.unsubscribe().catch(() => {})
    return { ok: false, reason: 'error', message: saved.message }
  }
  return { ok: true }
}

export async function turnOffHere(): Promise<void> {
  const subscription = await currentSubscription()
  if (!subscription) return
  await call('/api/push-subscriptions', json('DELETE', { endpoint: subscription.endpoint }), '')
  await subscription.unsubscribe().catch(() => {})
}

function fromBase64Url(text: string): Uint8Array<ArrayBuffer> {
  const base64 = (text + '='.repeat((4 - (text.length % 4)) % 4)).replace(/-/g, '+').replace(/_/g, '/')
  const bytes = atob(base64)
  const out = new Uint8Array(bytes.length)
  for (let i = 0; i < bytes.length; i++) out[i] = bytes.charCodeAt(i)
  return out
}

/** "21:00" → "오후 9:00" */
export function timeLabel(time: string): string {
  const [h, m] = time.split(':').map(Number)
  const half = h < 12 ? '오전' : '오후'
  const hour = h % 12 === 0 ? 12 : h % 12
  return `${half} ${hour}:${String(m).padStart(2, '0')}`
}
