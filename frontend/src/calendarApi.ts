import type { Reading } from './api'
import { fetchManagedReadings } from './adminApi'

// ---- Calendar (달력) ----

/** A Korean day with readings. `thumbnailPhotoId` is null when no reading of the day has a photo. */
export type CalendarDay = { date: string; readingCount: number; thumbnailPhotoId: number | null }

/** Only the days that have readings, in date order. `month` is YYYY-MM. */
export type CalendarMonth = { month: string; days: CalendarDay[] }

/** Where a calendar gets its data: the user's own readings, or (read-only) an account an admin made. */
export type CalendarSource = {
  fetchMonth: (month: string) => Promise<CalendarMonth>
  fetchDay: (date: string) => Promise<Reading[]>
}

async function getJson<T>(url: string): Promise<T> {
  const res = await fetch(url)
  if (!res.ok) throw new Error(`GET ${url} ${res.status}`)
  return res.json()
}

export const ownCalendar: CalendarSource = {
  fetchMonth: (month) => getJson(`/api/calendar?month=${month}`),
  fetchDay: (date) => getJson(`/api/readings?date=${date}`),
}

export function managedCalendar(accountId: number): CalendarSource {
  return {
    fetchMonth: (month) => getJson(`/api/admin/accounts/${accountId}/calendar?month=${month}`),
    fetchDay: (date) => fetchManagedReadings(accountId, date),
  }
}


export function photoThumbnailUrl(photoId: number): string {
  return `/api/photos/${photoId}/thumbnail`
}

export type DeletePhotoResult = { ok: true } | { ok: false; message: string }

/** Deletes only the photo of one of the user's own readings; the reading stays. */
export async function deleteReadingPhoto(readingId: number): Promise<DeletePhotoResult> {
  let res: Response
  try {
    res = await fetch(`/api/readings/${readingId}/photo`, { method: 'DELETE' })
  } catch {
    return { ok: false, message: '인터넷 연결을 확인한 뒤 다시 해 주세요.' }
  }
  if (res.ok) return { ok: true }
  if (res.status === 404) return { ok: false, message: '사진이 이미 없어요.' }
  return { ok: false, message: '사진을 지우지 못했어요. 잠시 뒤 다시 해 주세요.' }
}

/** Today in Korean time as YYYY-MM-DD. */
export function koreanToday(): string {
  return new Date().toLocaleDateString('sv-SE', { timeZone: 'Asia/Seoul' })
}

/** "2026-01" moved by `delta` months. */
export function addMonths(month: string, delta: number): string {
  const [y, m] = month.split('-').map(Number)
  const index = y * 12 + (m - 1) + delta
  return `${Math.floor(index / 12)}-${String((index % 12) + 1).padStart(2, '0')}`
}
