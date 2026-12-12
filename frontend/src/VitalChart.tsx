import { useEffect, useRef, useState } from 'react'
import { shortDate, type ChartData, type ChartDay, type Vital } from './chartApi'

/**
 * One vital on its own chart (never two y-scales on one plot): every reading as a gray dot,
 * the daily average and the daily minimum as lines. A day without readings breaks the lines.
 * Records only: no reference lines, no normal/abnormal colors.
 */

const DAY_MS = 24 * 60 * 60 * 1000
const KOREA_OFFSET_MS = 9 * 60 * 60 * 1000

const HEIGHT = 280
const MARGIN = { top: 16, right: 16, bottom: 40, left: 58 }

/** Milliseconds since the start of the chart range, on a Korean-day scale. */
function dayStartMs(date: string): number {
  return Date.parse(`${date}T00:00:00Z`) - KOREA_OFFSET_MS
}

function niceTicks(lo: number, hi: number, step: number): number[] {
  const ticks: number[] = []
  for (let v = Math.ceil(lo / step) * step; v <= hi; v += step) ticks.push(v)
  return ticks
}

function domainFor(vital: Vital, values: number[]): { lo: number; hi: number; step: number } {
  const min = Math.min(...values)
  const max = Math.max(...values)
  if (vital === 'spo2') {
    const step = max - min > 12 ? 5 : 2
    const lo = Math.max(0, Math.floor((min - 1) / step) * step)
    const hi = Math.min(100, Math.max(lo + step * 2, Math.ceil((max + 1) / step) * step))
    return { lo, hi, step }
  }
  const step = max - min > 40 ? 20 : 10
  const lo = Math.max(0, Math.floor((min - 3) / step) * step)
  const hi = Math.max(lo + step * 2, Math.ceil((max + 3) / step) * step)
  return { lo, hi, step }
}

function useWidth<T extends HTMLElement>() {
  const ref = useRef<T>(null)
  const [width, setWidth] = useState(340)
  useEffect(() => {
    const el = ref.current
    if (!el) return
    const observer = new ResizeObserver(([entry]) => setWidth(Math.max(260, entry.contentRect.width)))
    observer.observe(el)
    return () => observer.disconnect()
  }, [])
  return { ref, width }
}

/** Line path through consecutive days; a day with no value starts a new segment (a gap). */
function gappedPath(days: ChartDay[], value: (d: ChartDay) => number | null, x: (i: number) => number,
                    y: (v: number) => number): string {
  let path = ''
  let drawing = false
  days.forEach((day, i) => {
    const v = value(day)
    if (v === null) {
      drawing = false
      return
    }
    path += `${drawing ? 'L' : 'M'}${x(i).toFixed(1)},${y(v).toFixed(1)}`
    drawing = true
  })
  return path
}

export function VitalChart({
  data,
  vital,
  selectedDay,
  onSelectDay,
}: {
  data: ChartData
  vital: Vital
  selectedDay: number | null
  onSelectDay: (index: number) => void
}) {
  const { ref, width } = useWidth<HTMLDivElement>()
  const days = data.days
  const average = (d: ChartDay) => (vital === 'spo2' ? d.spo2Average : d.pulseAverage)
  const minimum = (d: ChartDay) => (vital === 'spo2' ? d.spo2Minimum : d.pulseMinimum)
  const pointValue = (p: ChartData['points'][number]) => (vital === 'spo2' ? p.spo2 : p.pulse)

  const values = data.points.map(pointValue)
  const { lo, hi, step } = domainFor(vital, values)

  const plotW = width - MARGIN.left - MARGIN.right
  const plotH = HEIGHT - MARGIN.top - MARGIN.bottom
  const columnW = plotW / days.length
  const rangeStart = dayStartMs(data.from)
  // A day's summary sits in the middle of its column; a reading sits at its time of day.
  const dayX = (i: number) => MARGIN.left + columnW * (i + 0.5)
  const timeX = (iso: string) => MARGIN.left + ((Date.parse(iso) - rangeStart) / DAY_MS) * columnW
  const y = (v: number) => MARGIN.top + plotH - ((v - lo) / (hi - lo)) * plotH

  // About four date labels fit under a phone-width chart without overlapping.
  const labelEvery = Math.max(1, Math.ceil(days.length / 4))
  const last = days.length - 1
  const showLabel = (i: number) => i % labelEvery === 0 || (i === last && last % labelEvery >= labelEvery / 2)
  const dotR = days.length <= 7 ? 5 : 4
  const unit = vital === 'spo2' ? '%' : ''

  return (
    <div ref={ref} className="vital-chart">
      <svg width={width} height={HEIGHT} role="img"
           aria-label={vital === 'spo2' ? '산소포화도 그래프' : '맥박 그래프'}>
        {/* Recessive grid: solid hairlines. */}
        {niceTicks(lo, hi, step).map((t) => (
          <g key={t}>
            <line x1={MARGIN.left} x2={width - MARGIN.right} y1={y(t)} y2={y(t)} className="grid" />
            <text x={MARGIN.left - 8} y={y(t)} className="tick" textAnchor="end" dominantBaseline="middle">
              {t}{unit}
            </text>
          </g>
        ))}
        <line x1={MARGIN.left} x2={width - MARGIN.right} y1={MARGIN.top + plotH} y2={MARGIN.top + plotH}
              className="axis" />
        {days.map((day, i) =>
          showLabel(i) ? (
            <text key={day.date} x={dayX(i)} y={HEIGHT - 12} className="tick" textAnchor="middle">
              {shortDate(day.date)}
            </text>
          ) : null,
        )}

        {selectedDay !== null && (
          <line x1={dayX(selectedDay)} x2={dayX(selectedDay)} y1={MARGIN.top} y2={MARGIN.top + plotH}
                className="crosshair" />
        )}

        {/* Every reading. */}
        {data.points.map((p) => (
          <circle key={p.measuredAt + pointValue(p)} cx={timeX(p.measuredAt)} cy={y(pointValue(p))} r={dotR - 1}
                  className="dot-reading" />
        ))}

        <path d={gappedPath(days, minimum, dayX, y)} className="line-minimum" />
        <path d={gappedPath(days, average, dayX, y)} className="line-average" />
        {days.map((day, i) => {
          const a = average(day)
          const m = minimum(day)
          return (
            <g key={day.date}>
              {m !== null && <circle cx={dayX(i)} cy={y(m)} r={dotR} className="dot-minimum" />}
              {a !== null && <circle cx={dayX(i)} cy={y(a)} r={dotR} className="dot-average" />}
            </g>
          )
        })}

        {/* Tap anywhere in a day's column to read that day's numbers. */}
        {days.map((day, i) => (
          <rect key={day.date} x={MARGIN.left + columnW * i} y={MARGIN.top} width={columnW} height={plotH}
                className="hit" onClick={() => onSelectDay(i)}>
            <title>{shortDate(day.date)}</title>
          </rect>
        ))}
      </svg>
    </div>
  )
}
