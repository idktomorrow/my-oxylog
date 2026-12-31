import { render, screen, within } from '@testing-library/react'
import userEvent from '@testing-library/user-event'
import { describe, expect, it, vi } from 'vitest'
import { SummaryScreen } from './SummaryScreen'
import type { VisitSummary } from './summaryApi'

/** A synthetic summary of `days` days ending 2026-01-15, with readings on the last day only. */
function summaryOf(days: number): VisitSummary {
  const dates = Array.from({ length: days }, (_, i) =>
    new Date(Date.UTC(2026, 0, 15 - (days - 1) + i)).toISOString().slice(0, 10))
  const empty = { count: 0, spo2Minimum: null, spo2Average: null, spo2Maximum: null, pulseMinimum: null, pulseAverage: null, pulseMaximum: null }
  const last = { count: 2, spo2Minimum: 93, spo2Average: 94, spo2Maximum: 95, pulseMinimum: 70, pulseAverage: 75, pulseMaximum: 80 }
  return {
    username: 'synthetic-user',
    from: dates[0],
    to: dates[days - 1],
    daysWithReadings: 1,
    overall: last,
    days: dates.map((date, i) => ({ date, stats: i === days - 1 ? last : empty })),
    readings: [
      { id: 1, measuredAt: '2026-01-14T23:10:00Z', spo2: 93, pulse: 80, pi: 1, activity: 'REST', breathlessness: 'SLIGHT',
        oxygenInUse: true, photoId: null, recognizedSpo2: null, recognizedPulse: null, recognizedPi: null, memo: '합성 메모' },
      { id: 2, measuredAt: '2026-01-15T03:00:00Z', spo2: 95, pulse: 70, pi: null, activity: null, breathlessness: null,
        oxygenInUse: null, photoId: null, recognizedSpo2: null, recognizedPulse: null, recognizedPi: null, memo: null },
    ],
  }
}

describe('SummaryScreen (진료용 요약)', () => {
  it('starts with two weeks and shows each day, the whole period and every reading', async () => {
    const source = vi.fn(async (days: number) => summaryOf(days))
    render(<SummaryScreen source={source} onBack={vi.fn()} />)

    const sheet = await screen.findByRole('article', { name: '진료용 요약' })
    expect(source).toHaveBeenCalledWith(14)
    expect(sheet).toHaveTextContent('synthetic-user · 1월 2일 (금) ~ 1월 15일 (목) (14일)')
    expect(sheet).toHaveTextContent('측정 2번 · 기록한 날 1일 / 14일')
    expect(within(sheet).getAllByText('기록 없음')).toHaveLength(13)
    expect(sheet).toHaveTextContent('PI 1.0 · 휴식 · 약간 숨참 · 산소 착용')
    expect(sheet).toHaveTextContent('합성 메모')
  })

  it('shows no rating words or reference values', async () => {
    render(<SummaryScreen source={async (d) => summaryOf(d)} onBack={vi.fn()} />)

    const sheet = await screen.findByRole('article', { name: '진료용 요약' })
    for (const word of ['정상', '위험', '주의', '나쁨', '좋음']) expect(sheet).not.toHaveTextContent(word)
  })

  it('switches to four weeks', async () => {
    const source = vi.fn(async (days: number) => summaryOf(days))
    render(<SummaryScreen source={source} onBack={vi.fn()} />)
    await screen.findByRole('article', { name: '진료용 요약' })

    await userEvent.click(screen.getByRole('button', { name: '4주' }))

    expect(source).toHaveBeenLastCalledWith(28)
    expect(await screen.findByText(/\(28일\)/)).toBeInTheDocument()
  })

  it('the PDF button opens the print dialog', async () => {
    const print = vi.spyOn(window, 'print').mockImplementation(() => {})
    render(<SummaryScreen source={async (d) => summaryOf(d)} onBack={vi.fn()} />)
    await screen.findByRole('article', { name: '진료용 요약' })

    await userEvent.click(screen.getByRole('button', { name: 'PDF로 저장 · 인쇄' }))

    expect(print).toHaveBeenCalled()
  })

  it('says so when there are no readings in the period', async () => {
    const none = (days: number) => ({ ...summaryOf(days), daysWithReadings: 0, readings: [],
      overall: { ...summaryOf(days).days[0].stats } })
    render(<SummaryScreen source={async (d) => none(d)} onBack={vi.fn()} />)

    expect(await screen.findByText('이 기간에는 기록이 없어요.')).toBeInTheDocument()
  })
})
