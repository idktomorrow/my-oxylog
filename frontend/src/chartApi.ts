// ---- Chart (그래프) ----

export type ChartPoint = { measuredAt: string; spo2: number; pulse: number }

/** One Korean day. Values are null on a day without readings. */
export type ChartDay = {
  date: string // YYYY-MM-DD, Korean date
  spo2Average: number | null
  spo2Minimum: number | null
  pulseAverage: number | null
  pulseMinimum: number | null
}

export type ChartData = { from: string; to: string; points: ChartPoint[]; days: ChartDay[] }

/** The last `days` Korean days, today included. */
export async function fetchChart(days: number): Promise<ChartData> {
  const res = await fetch(`/api/chart?days=${days}`)
  if (!res.ok) throw new Error(`GET /api/chart ${res.status}`)
  return res.json()
}

export type Vital = 'spo2' | 'pulse'

/** "2026-01-15" -> "1/15" */
export function shortDate(date: string): string {
  const [, m, d] = date.split('-')
  return `${Number(m)}/${Number(d)}`
}
