export type Me = { username: string; role: 'ADMIN' | 'USER' }

export type LoginResult = { ok: true } | { ok: false; message: string }

const NETWORK_ERROR = '인터넷 연결을 확인한 뒤 다시 해 주세요.'

/** Returns the logged-in user, or null if not logged in. */
export async function fetchMe(): Promise<Me | null> {
  const res = await fetch('/api/me')
  if (res.status === 401) return null
  if (!res.ok) throw new Error(`GET /api/me ${res.status}`)
  return res.json()
}

export async function login(username: string, password: string): Promise<LoginResult> {
  let res: Response
  try {
    res = await fetch('/api/login', {
      method: 'POST',
      headers: { 'Content-Type': 'application/json' },
      body: JSON.stringify({ username, password }),
    })
  } catch {
    return { ok: false, message: NETWORK_ERROR }
  }
  if (res.ok) return { ok: true }
  const body = await res.json().catch(() => null)
  return { ok: false, message: body?.message ?? '잠시 뒤 다시 해 주세요.' }
}

export async function logout(): Promise<void> {
  await fetch('/api/logout', { method: 'POST' })
}

// ---- Readings (측정 기록) ----

export type Activity = 'REST' | 'DAILY_LIFE' | 'AFTER_EXERCISE' | 'AFTER_WAKING'
export type Breathlessness = 'NONE' | 'SLIGHT' | 'MODERATE' | 'SEVERE'

export type Reading = {
  id: number
  measuredAt: string // ISO instant
  spo2: number
  pulse: number
  pi: number | null
  activity: Activity | null
  breathlessness: Breathlessness | null
  oxygenInUse: boolean | null
}

export type NewReading = Omit<Reading, 'id' | 'measuredAt' | 'spo2' | 'pulse'> & {
  measuredAt: string | null
  spo2: number | null
  pulse: number | null
}

export type SaveResult = { ok: true; reading: Reading } | { ok: false; message: string }

export const ACTIVITY_LABELS: Record<Activity, string> = {
  REST: '휴식',
  DAILY_LIFE: '일상생활',
  AFTER_EXERCISE: '운동·걷기 후',
  AFTER_WAKING: '자고 일어나서',
}

export const BREATHLESSNESS_LABELS: Record<Breathlessness, string> = {
  NONE: '평범',
  SLIGHT: '약간 숨참',
  MODERATE: '숨참',
  SEVERE: '많이 숨참',
}

/** Today's readings (Korean time), oldest first. */
export async function fetchTodaysReadings(): Promise<Reading[]> {
  const res = await fetch('/api/readings')
  if (!res.ok) throw new Error(`GET /api/readings ${res.status}`)
  return res.json()
}

/** Saves a new reading, or fixes an existing one when `id` is given. */
export async function saveReading(reading: NewReading, id?: number): Promise<SaveResult> {
  let res: Response
  try {
    res = await fetch(id === undefined ? '/api/readings' : `/api/readings/${id}`, {
      method: id === undefined ? 'POST' : 'PUT',
      headers: { 'Content-Type': 'application/json' },
      body: JSON.stringify(reading),
    })
  } catch {
    return { ok: false, message: NETWORK_ERROR }
  }
  if (res.ok) return { ok: true, reading: await res.json() }
  const body = await res.json().catch(() => null)
  return { ok: false, message: body?.message ?? '잠시 뒤 다시 해 주세요.' }
}

export type DeleteResult = { ok: true } | { ok: false; message: string }

export async function deleteReading(id: number): Promise<DeleteResult> {
  let res: Response
  try {
    res = await fetch(`/api/readings/${id}`, { method: 'DELETE' })
  } catch {
    return { ok: false, message: NETWORK_ERROR }
  }
  if (res.ok) return { ok: true }
  const body = await res.json().catch(() => null)
  return { ok: false, message: body?.message ?? '잠시 뒤 다시 해 주세요.' }
}
