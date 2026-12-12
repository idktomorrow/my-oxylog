import { useState, type FormEvent } from 'react'
import {
  ACTIVITY_LABELS,
  BREATHLESSNESS_LABELS,
  saveReading,
  type Activity,
  type Breathlessness,
} from './api'

/** "2026-01-15T09:05" in the phone's local time, the format a datetime-local input uses. */
function localDateTimeValue(date: Date): string {
  const pad = (n: number) => String(n).padStart(2, '0')
  return `${date.getFullYear()}-${pad(date.getMonth() + 1)}-${pad(date.getDate())}T${pad(date.getHours())}:${pad(date.getMinutes())}`
}

function toNumberOrNull(text: string): number | null {
  const trimmed = text.trim().replace(',', '.')
  if (trimmed === '') return null
  const n = Number(trimmed)
  return Number.isFinite(n) ? n : NaN
}

/** Manual entry of one reading. Vitals and time are needed; everything else may stay empty. */
export function ReadingForm({ onSaved, onCancel }: { onSaved: () => void; onCancel: () => void }) {
  const [spo2, setSpo2] = useState('')
  const [pulse, setPulse] = useState('')
  const [pi, setPi] = useState('')
  const [openedAt] = useState(() => localDateTimeValue(new Date()))
  const [measuredAt, setMeasuredAt] = useState(openedAt)
  const [activity, setActivity] = useState<Activity | null>(null)
  const [breathlessness, setBreathlessness] = useState<Breathlessness | null>(null)
  const [oxygenInUse, setOxygenInUse] = useState<boolean | null>(null)
  const [error, setError] = useState<string | null>(null)
  const [busy, setBusy] = useState(false)

  async function submit(e: FormEvent) {
    e.preventDefault()
    const piValue = toNumberOrNull(pi)
    if (Number.isNaN(piValue)) {
      setError('PI는 숫자로 넣어 주세요. 모르면 비워 두세요.')
      return
    }
    setBusy(true)
    setError(null)
    const result = await saveReading({
      // The server checks the ranges and explains any problem in plain words.
      spo2: toNumberOrNull(spo2),
      pulse: toNumberOrNull(pulse),
      pi: piValue,
      measuredAt: measuredAt ? new Date(measuredAt).toISOString() : null,
      activity,
      breathlessness,
      oxygenInUse,
    })
    setBusy(false)
    if (result.ok) onSaved()
    else setError(result.message)
  }

  return (
    <main className="screen">
      <h1>직접 입력</h1>
      <form onSubmit={submit} noValidate>
        <div className="vitals-grid">
          <label htmlFor="spo2">산소포화도 (%)</label>
          <input id="spo2" className="vital-input" inputMode="numeric" value={spo2} onChange={(e) => setSpo2(e.target.value)} />
          <label htmlFor="pulse">맥박</label>
          <input id="pulse" className="vital-input" inputMode="numeric" value={pulse} onChange={(e) => setPulse(e.target.value)} />
          <label htmlFor="pi">PI (몰라도 돼요)</label>
          <input id="pi" className="vital-input" inputMode="decimal" value={pi} onChange={(e) => setPi(e.target.value)} />
        </div>

        <label htmlFor="measuredAt">잰 시각</label>
        <input
          id="measuredAt"
          type="datetime-local"
          value={measuredAt}
          max={openedAt}
          onChange={(e) => setMeasuredAt(e.target.value)}
        />

        <p className="hint">아래는 고르지 않아도 돼요.</p>
        <ChoiceGroup label="상황" labels={ACTIVITY_LABELS} value={activity} onChange={setActivity} />
        <ChoiceGroup label="숨참 정도" labels={BREATHLESSNESS_LABELS} value={breathlessness} onChange={setBreathlessness} />
        <ChoiceGroup
          label="산소 착용"
          labels={{ on: '켬', off: '끔' }}
          value={oxygenInUse === null ? null : oxygenInUse ? 'on' : 'off'}
          onChange={(v) => setOxygenInUse(v === null ? null : v === 'on')}
        />

        {error && (
          <p className="error" role="alert">
            {error}
          </p>
        )}
        <button type="submit" className="primary" disabled={busy}>
          {busy ? '저장하는 중이에요…' : '저장'}
        </button>
        <button type="button" className="secondary" onClick={onCancel} disabled={busy}>
          취소
        </button>
      </form>
    </main>
  )
}

/** Big one-tap buttons. Tapping the chosen one again clears the choice. */
function ChoiceGroup<K extends string>({
  label,
  labels,
  value,
  onChange,
}: {
  label: string
  labels: Record<K, string>
  value: K | null
  onChange: (value: K | null) => void
}) {
  return (
    <fieldset className="choice-group">
      <legend>{label}</legend>
      <div className="choices">
        {(Object.keys(labels) as K[]).map((key) => (
          <button
            key={key}
            type="button"
            className={key === value ? 'choice selected' : 'choice'}
            aria-pressed={key === value}
            onClick={() => onChange(key === value ? null : key)}
          >
            {labels[key]}
          </button>
        ))}
      </div>
    </fieldset>
  )
}
