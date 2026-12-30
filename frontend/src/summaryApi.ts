import type { Reading } from './api'
import type { ChartData } from './chartApi'

// ---- 진료용 요약 (summary for a doctor's visit) ----

export type SummaryStats = {
  count: number
  spo2Minimum: number | null
  spo2Average: number | null
  spo2Maximum: number | null
  pulseMinimum: number | null
  pulseAverage: number | null
  pulseMaximum: number | null
}

export type VisitSummary = {
  username: string
  from: string // YYYY-MM-DD, Korean date
  to: string
  daysWithReadings: number
  overall: SummaryStats
  days: { date: string; stats: SummaryStats }[]
  readings: Reading[]
}

export type SummarySource = (days: number) => Promise<VisitSummary>

async function get(url: string): Promise<VisitSummary> {
  const res = await fetch(url)
  if (!res.ok) throw new Error(`GET ${url} ${res.status}`)
  return res.json()
}

export const ownSummary: SummarySource = (days) => get(`/api/summary?days=${days}`)

export function managedSummary(accountId: number): SummarySource {
  return (days) => get(`/api/admin/accounts/${accountId}/summary?days=${days}`)
}

/** The same shape the 그래프 screen draws, so the summary can reuse its chart. */
export function asChartData(summary: VisitSummary): ChartData {
  return {
    from: summary.from,
    to: summary.to,
    points: summary.readings.map((r) => ({ measuredAt: r.measuredAt, spo2: r.spo2, pulse: r.pulse })),
    days: summary.days.map(({ date, stats }) => ({
      date,
      spo2Average: stats.spo2Average,
      spo2Minimum: stats.spo2Minimum,
      pulseAverage: stats.pulseAverage,
      pulseMinimum: stats.pulseMinimum,
    })),
  }
}
