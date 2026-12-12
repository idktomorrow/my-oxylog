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
