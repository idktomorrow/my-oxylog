import type { Reading } from './api'

// ---- Admin (관리자) API: only admins get past the server's checks. ----

export type ManagedAccount = { id: number; username: string }

export type AdminResult = { ok: true } | { ok: false; message: string }

const NETWORK_ERROR = '인터넷 연결을 확인한 뒤 다시 해 주세요.'

async function send(url: string, body: unknown): Promise<AdminResult> {
  let res: Response
  try {
    res = await fetch(url, {
      method: 'POST',
      headers: { 'Content-Type': 'application/json' },
      body: JSON.stringify(body),
    })
  } catch {
    return { ok: false, message: NETWORK_ERROR }
  }
  if (res.ok) return { ok: true }
  const data = await res.json().catch(() => null)
  return { ok: false, message: data?.message ?? '잠시 뒤 다시 해 주세요.' }
}

/** The accounts this admin created. */
export async function fetchManagedAccounts(): Promise<ManagedAccount[]> {
  const res = await fetch('/api/admin/accounts')
  if (!res.ok) throw new Error(`GET /api/admin/accounts ${res.status}`)
  return res.json()
}

export function createAccount(username: string, password: string): Promise<AdminResult> {
  return send('/api/admin/accounts', { username, password })
}

export function resetPassword(accountId: number, password: string): Promise<AdminResult> {
  return send(`/api/admin/accounts/${accountId}/password`, { password })
}

/** One Korean day (YYYY-MM-DD) of a managed account's readings, oldest first. */
export async function fetchManagedReadings(accountId: number, date: string): Promise<Reading[]> {
  const res = await fetch(`/api/admin/accounts/${accountId}/readings?date=${date}`)
  if (!res.ok) throw new Error(`GET managed readings ${res.status}`)
  return res.json()
}
