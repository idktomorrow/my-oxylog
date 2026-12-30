import { BackButton } from './BackButton'
import { useEffect, useState } from 'react'
import { fetchChart, shortDate, type ChartData, type ChartDay, type Vital } from './chartApi'
import { VitalChart } from './VitalChart'
import { SummaryScreen } from './SummaryScreen'
import { ownSummary } from './summaryApi'
import './chart.css'

/** Range buttons. The exact set will be adjusted from the user's feedback. */
const RANGES = [
  { days: 7, label: '1주' },
  { days: 30, label: '1달' },
] as const

const WEEKDAYS = ['일', '월', '화', '수', '목', '금', '토']

function dayLabel(date: string): string {
  const weekday = WEEKDAYS[new Date(`${date}T00:00:00Z`).getUTCDay()]
  return `${shortDate(date)} (${weekday})`
}

function fmt(v: number | null, unit = ''): string {
  if (v === null) return '-'
  return `${Number.isInteger(v) ? v : v.toFixed(1)}${unit}`
}

export function ChartScreen({ onBack }: { onBack: () => void }) {
  const [days, setDays] = useState<number>(RANGES[0].days)
  const [data, setData] = useState<ChartData | null>(null)
  const [loading, setLoading] = useState(true)
  const [loadError, setLoadError] = useState(false)
  const [selectedDay, setSelectedDay] = useState<number | null>(null)
  const [showTable, setShowTable] = useState(false)
  const [showSummary, setShowSummary] = useState(false)

  useEffect(() => {
    let cancelled = false
    fetchChart(days)
      .then((d) => {
        if (cancelled) return
        setData(d)
        setSelectedDay(null)
        setLoadError(false)
      })
      .catch(() => !cancelled && setLoadError(true))
      .finally(() => !cancelled && setLoading(false))
    return () => {
      cancelled = true
    }
  }, [days])

  if (showSummary) return <SummaryScreen source={ownSummary} onBack={() => setShowSummary(false)} />

  const counts = data ? countByDay(data) : []
  const hasReadings = data !== null && data.points.length > 0

  return (
    <main className="screen chart-screen">
      <BackButton onBack={onBack} />
      <h1>그래프</h1>

      <div className="range-buttons" role="group" aria-label="기간">
        {RANGES.map((r) => (
          <button key={r.days} type="button" className={`choice${days === r.days ? ' selected' : ''}`}
                  aria-pressed={days === r.days} onClick={() => {
                    if (r.days === days) return
                    setLoading(true)
                    setDays(r.days)
                  }}>
            {r.label}
          </button>
        ))}
      </div>

      {data && <p className="chart-period">{dayLabel(data.from)} ~ {dayLabel(data.to)}</p>}
      {loadError && <p className="error">그래프를 불러오지 못했어요. 잠시 뒤 다시 열어 주세요.</p>}
      {data === null && loading && <p className="hint">불러오는 중이에요…</p>}
      {data !== null && !hasReadings && <p className="hint">이 기간에는 기록이 없어요.</p>}

      {data !== null && hasReadings && (
        <div className={loading ? 'chart-body refreshing' : 'chart-body'}>
          <ul className="chart-legend">
            <li><span className="key key-average" />하루 평균</li>
            <li><span className="key key-minimum" />하루 최저</li>
            <li><span className="key key-reading" />측정 한 번</li>
          </ul>

          {(['spo2', 'pulse'] as Vital[]).map((vital) => (
            <section key={vital} className="chart-card">
              <h2>{vital === 'spo2' ? '산소포화도 (%)' : '맥박 (회/분)'}</h2>
              <VitalChart data={data} vital={vital} selectedDay={selectedDay} onSelectDay={setSelectedDay} />
            </section>
          ))}

          <DayReadout day={selectedDay === null ? null : data.days[selectedDay]}
                      count={selectedDay === null ? 0 : counts[selectedDay]} />

          <button type="button" className="secondary" onClick={() => setShowTable((s) => !s)}
                  aria-expanded={showTable}>
            {showTable ? '날짜별 숫자 닫기' : '날짜별 숫자 보기'}
          </button>
          {showTable && <DayTable days={data.days} counts={counts} />}
          <button type="button" className="secondary" onClick={() => setShowSummary(true)}>
            병원에 보여 줄 요약
          </button>
        </div>
      )}
    </main>
  )
}

function countByDay(data: ChartData): number[] {
  const index = new Map(data.days.map((d, i) => [d.date, i]))
  const counts = data.days.map(() => 0)
  for (const p of data.points) {
    const date = new Date(p.measuredAt).toLocaleDateString('sv-SE', { timeZone: 'Asia/Seoul' })
    const i = index.get(date)
    if (i !== undefined) counts[i]++
  }
  return counts
}

function DayReadout({ day, count }: { day: ChartDay | null; count: number }) {
  if (day === null) {
    return <p className="day-readout hint">그래프에서 날짜를 누르면 그날 숫자가 여기 나와요.</p>
  }
  return (
    <div className="day-readout" role="status">
      <strong className="day-readout-date">{dayLabel(day.date)}</strong>
      {count === 0 ? (
        <p>이날은 기록이 없어요.</p>
      ) : (
        <>
          <p>측정 {count}번</p>
          <p>산소포화도 평균 <strong>{fmt(day.spo2Average, '%')}</strong> · 최저 <strong>{fmt(day.spo2Minimum, '%')}</strong></p>
          <p>맥박 평균 <strong>{fmt(day.pulseAverage)}</strong> · 최저 <strong>{fmt(day.pulseMinimum)}</strong></p>
        </>
      )}
    </div>
  )
}

function DayTable({ days, counts }: { days: ChartDay[]; counts: number[] }) {
  return (
    <table className="day-table">
      <thead>
        <tr>
          <th scope="col">날짜</th>
          <th scope="col">산소<br />평균 / 최저</th>
          <th scope="col">맥박<br />평균 / 최저</th>
        </tr>
      </thead>
      <tbody>
        {days.map((d, i) => (
          <tr key={d.date}>
            <th scope="row">{dayLabel(d.date)}{counts[i] > 0 && <span className="count"> {counts[i]}번</span>}</th>
            {counts[i] === 0 ? (
              <td colSpan={2} className="empty">기록 없음</td>
            ) : (
              <>
                <td>{fmt(d.spo2Average)} / {fmt(d.spo2Minimum)}</td>
                <td>{fmt(d.pulseAverage)} / {fmt(d.pulseMinimum)}</td>
              </>
            )}
          </tr>
        ))}
      </tbody>
    </table>
  )
}
