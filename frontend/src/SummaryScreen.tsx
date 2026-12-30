import { useEffect, useMemo, useState } from 'react'
import { ACTIVITY_LABELS, BREATHLESSNESS_LABELS, type Reading } from './api'
import { BackButton } from './BackButton'
import { type Vital } from './chartApi'
import { asChartData, type SummarySource, type SummaryStats, type VisitSummary } from './summaryApi'
import { VitalChart } from './VitalChart'
import './chart.css'
import './summary.css'

const RANGES = [
  { days: 7, label: '1주' },
  { days: 14, label: '2주' },
  { days: 28, label: '4주' },
] as const

const WEEKDAYS = ['일', '월', '화', '수', '목', '금', '토']

/** "2026-01-15" -> "1월 15일 (목)" */
function longDay(date: string): string {
  const d = new Date(`${date}T00:00:00Z`)
  return `${d.getUTCMonth() + 1}월 ${d.getUTCDate()}일 (${WEEKDAYS[d.getUTCDay()]})`
}

function shortDay(date: string): string {
  const d = new Date(`${date}T00:00:00Z`)
  return `${d.getUTCMonth() + 1}/${d.getUTCDate()} ${WEEKDAYS[d.getUTCDay()]}`
}

function koreanDate(iso: string): string {
  return new Date(iso).toLocaleDateString('sv-SE', { timeZone: 'Asia/Seoul' })
}

function koreanTime(iso: string): string {
  return new Date(iso).toLocaleTimeString('ko-KR', { timeZone: 'Asia/Seoul', hour: 'numeric', minute: '2-digit' })
}

function fmt(v: number | null): string {
  if (v === null) return '-'
  return Number.isInteger(v) ? String(v) : v.toFixed(1)
}

function triple(min: number | null, avg: number | null, max: number | null): string {
  return `${fmt(min)}/${fmt(avg)}/${fmt(max)}`
}

/**
 * 진료용 요약: one page of the chosen days to show at a doctor's visit, on the phone or saved as a PDF
 * with the phone's print. Records only: no reference lines, no normal/abnormal marks.
 */
export function SummaryScreen({ source, onBack }: { source: SummarySource; onBack: () => void }) {
  const [days, setDays] = useState<number>(14)
  const [summary, setSummary] = useState<VisitSummary | null>(null)
  const [loadError, setLoadError] = useState(false)

  useEffect(() => {
    let cancelled = false
    source(days)
      .then((s) => {
        if (cancelled) return
        setSummary(s)
        setLoadError(false)
      })
      .catch(() => !cancelled && setLoadError(true))
    return () => {
      cancelled = true
    }
  }, [source, days])

  const chart = useMemo(() => (summary ? asChartData(summary) : null), [summary])
  const showing = summary !== null && summary.days.length === days ? summary : null

  return (
    <main className="screen summary-screen">
      <div className="no-print">
        <BackButton onBack={onBack} />
        <h1>진료용 요약</h1>
        <p className="hint">병원에서 이 화면을 보여 주거나, 아래 버튼으로 PDF 파일로 저장하거나 인쇄할 수 있어요.</p>
        <div className="range-buttons" role="group" aria-label="기간">
          {RANGES.map((r) => (
            <button key={r.days} type="button" className={`choice${days === r.days ? ' selected' : ''}`}
                    aria-pressed={days === r.days} onClick={() => setDays(r.days)}>
              {r.label}
            </button>
          ))}
        </div>
        <button type="button" className="primary" disabled={showing === null} onClick={() => window.print()}>
          PDF로 저장 · 인쇄
        </button>
        <p className="hint">버튼을 누른 뒤 프린터 자리에서 "PDF로 저장"을 고르면 파일로 저장돼요.</p>
      </div>

      {loadError && <p className="error">요약을 불러오지 못했어요. 잠시 뒤 다시 열어 주세요.</p>}
      {showing === null && !loadError && <p className="hint">불러오는 중이에요…</p>}

      {showing !== null && chart !== null && <Sheet summary={showing} chart={chart} />}
    </main>
  )
}

function Sheet({ summary, chart }: { summary: VisitSummary; chart: ReturnType<typeof asChartData> }) {
  const o = summary.overall
  const byDay = new Map<string, Reading[]>()
  for (const r of summary.readings) {
    const date = koreanDate(r.measuredAt)
    byDay.set(date, [...(byDay.get(date) ?? []), r])
  }

  return (
    <article className="summary-sheet" aria-label="진료용 요약">
      <header className="summary-head">
        <h2>산소포화도 · 맥박 기록 요약</h2>
        <p>
          <strong>{summary.username}</strong> · {longDay(summary.from)} ~ {longDay(summary.to)} ({summary.days.length}일)
        </p>
        <p>
          측정 {o.count}번 · 기록한 날 {summary.daysWithReadings}일 / {summary.days.length}일
        </p>
      </header>

      {o.count === 0 ? (
        <p className="hint">이 기간에는 기록이 없어요.</p>
      ) : (
        <>
          <section className="summary-block">
            <h3>기간 전체</h3>
            <table className="summary-table">
              <thead>
                <tr>
                  <th scope="col" />
                  <th scope="col">최저</th>
                  <th scope="col">평균</th>
                  <th scope="col">최고</th>
                </tr>
              </thead>
              <tbody>
                <OverallRow label="산소포화도 (%)" min={o.spo2Minimum} avg={o.spo2Average} max={o.spo2Maximum} />
                <OverallRow label="맥박 (회/분)" min={o.pulseMinimum} avg={o.pulseAverage} max={o.pulseMaximum} />
              </tbody>
            </table>
          </section>

          <section className="summary-block summary-charts">
            <h3>그래프</h3>
            <ul className="chart-legend">
              <li><span className="key key-average" />하루 평균</li>
              <li><span className="key key-minimum" />하루 최저</li>
              <li><span className="key key-reading" />측정 한 번</li>
            </ul>
            {(['spo2', 'pulse'] as Vital[]).map((vital) => (
              <div key={vital} className="chart-card">
                <h4>{vital === 'spo2' ? '산소포화도 (%)' : '맥박 (회/분)'}</h4>
                <VitalChart data={chart} vital={vital} selectedDay={null} onSelectDay={() => {}} />
              </div>
            ))}
          </section>

          <section className="summary-block">
            <h3>날짜별</h3>
            <table className="summary-table">
              <thead>
                <tr>
                  <th scope="col">날짜</th>
                  <th scope="col">횟수</th>
                  <th scope="col">산소 %<br /><small>최저/평균/최고</small></th>
                  <th scope="col">맥박<br /><small>최저/평균/최고</small></th>
                </tr>
              </thead>
              <tbody>
                {summary.days.map(({ date, stats }) => (
                  <DayRow key={date} date={date} stats={stats} />
                ))}
              </tbody>
            </table>
          </section>

          <section className="summary-block">
            <h3>기록 전체</h3>
            <table className="summary-table summary-readings">
              <thead>
                <tr>
                  <th scope="col">시각</th>
                  <th scope="col">산소</th>
                  <th scope="col">맥박</th>
                  <th scope="col">상황 · 메모</th>
                </tr>
              </thead>
              {[...byDay.entries()].map(([date, readings]) => (
                <tbody key={date}>
                  <tr className="summary-date-row">
                    <th scope="colgroup" colSpan={4}>{longDay(date)}</th>
                  </tr>
                  {readings.map((r) => (
                    <ReadingRow key={r.id} reading={r} />
                  ))}
                </tbody>
              ))}
            </table>
          </section>
        </>
      )}

      <footer className="summary-foot">
        산소일기 앱에 기록된 측정값을 그대로 모은 것이에요. 앱은 수치를 판단하지 않아요.
      </footer>
    </article>
  )
}

function OverallRow({ label, min, avg, max }: { label: string; min: number | null; avg: number | null; max: number | null }) {
  return (
    <tr>
      <th scope="row">{label}</th>
      <td>{fmt(min)}</td>
      <td>{fmt(avg)}</td>
      <td>{fmt(max)}</td>
    </tr>
  )
}

function DayRow({ date, stats }: { date: string; stats: SummaryStats }) {
  return (
    <tr>
      <th scope="row" className="nowrap">{shortDay(date)}</th>
      {stats.count === 0 ? (
        <td colSpan={3} className="empty">기록 없음</td>
      ) : (
        <>
          <td>{stats.count}</td>
          <td className="nowrap">{triple(stats.spo2Minimum, stats.spo2Average, stats.spo2Maximum)}</td>
          <td className="nowrap">{triple(stats.pulseMinimum, stats.pulseAverage, stats.pulseMaximum)}</td>
        </>
      )}
    </tr>
  )
}

function ReadingRow({ reading: r }: { reading: Reading }) {
  const details = [
    r.pi !== null ? `PI ${Number(r.pi).toFixed(1)}` : null,
    r.activity ? ACTIVITY_LABELS[r.activity] : null,
    r.breathlessness ? BREATHLESSNESS_LABELS[r.breathlessness] : null,
    r.oxygenInUse === null ? null : r.oxygenInUse ? '산소 착용' : '산소 안 씀',
  ].filter(Boolean)
  return (
    <tr>
      <td className="nowrap">{koreanTime(r.measuredAt)}</td>
      <td className="nowrap">{r.spo2}%</td>
      <td>{r.pulse}</td>
      <td className="summary-details">
        {details.join(' · ')}
        {r.memo && <span className="summary-memo">{r.memo}</span>}
      </td>
    </tr>
  )
}
