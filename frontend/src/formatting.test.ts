import { describe, expect, it } from 'vitest'
import { shortDate } from './chartApi'
import { timeLabel } from './reminderApi'
import { asChartData, type VisitSummary } from './summaryApi'

describe('timeLabel', () => {
  it.each([
    ['00:00', '오전 12:00'],
    ['09:05', '오전 9:05'],
    ['12:00', '오후 12:00'],
    ['21:30', '오후 9:30'],
  ])('%s → %s', (time, label) => {
    expect(timeLabel(time)).toBe(label)
  })
})

describe('shortDate', () => {
  it('drops the year and leading zeros', () => {
    expect(shortDate('2026-01-05')).toBe('1/5')
  })
})

describe('asChartData', () => {
  it('turns a 진료용 요약 into what the chart draws', () => {
    const summary: VisitSummary = {
      username: 'synthetic-user',
      from: '2026-01-14',
      to: '2026-01-15',
      daysWithReadings: 1,
      overall: stats(1, 95, 72),
      days: [
        { date: '2026-01-14', stats: stats(0, null, null) },
        { date: '2026-01-15', stats: stats(1, 95, 72) },
      ],
      readings: [reading('2026-01-14T23:30:00Z', 95, 72)],
    }

    expect(asChartData(summary)).toEqual({
      from: '2026-01-14',
      to: '2026-01-15',
      points: [{ measuredAt: '2026-01-14T23:30:00Z', spo2: 95, pulse: 72 }],
      days: [
        { date: '2026-01-14', spo2Average: null, spo2Minimum: null, pulseAverage: null, pulseMinimum: null },
        { date: '2026-01-15', spo2Average: 95, spo2Minimum: 95, pulseAverage: 72, pulseMinimum: 72 },
      ],
    })
  })
})

function stats(count: number, spo2: number | null, pulse: number | null) {
  return {
    count,
    spo2Minimum: spo2, spo2Average: spo2, spo2Maximum: spo2,
    pulseMinimum: pulse, pulseAverage: pulse, pulseMaximum: pulse,
  }
}

function reading(measuredAt: string, spo2: number, pulse: number) {
  return {
    id: 1, measuredAt, spo2, pulse, pi: null, activity: null, breathlessness: null, oxygenInUse: null,
    photoId: null, recognizedSpo2: null, recognizedPulse: null, recognizedPi: null, memo: null,
  }
}
