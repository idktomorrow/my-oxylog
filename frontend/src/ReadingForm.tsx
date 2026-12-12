import { useState, type FormEvent } from 'react'
import {
  ACTIVITY_LABELS,
  BREATHLESSNESS_LABELS,
  deleteReading,
  saveReading,
  type Reading,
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

/**
 * Manual entry of one reading, or fixing a saved one when `reading` is given (then it can also be
 * deleted). Vitals and time are needed; everything else may stay empty.
 */
export function ReadingForm({
  reading,
  onSaved,
  onDeleted,
  onCancel,
}: {
  reading?: Reading
  onSaved: () => void
  onDeleted?: () => void
  onCancel: () => void
}) {
  const [spo2, setSpo2] = useState(reading ? String(reading.spo2) : '')
  const [pulse, setPulse] = useState(reading ? String(reading.pulse) : '')
  const [pi, setPi] = useState(reading?.pi != null ? String(reading.pi) : '')
  const [openedAt] = useState(() => localDateTimeValue(new Date()))
  const [measuredAt, setMeasuredAt] = useState(() =>
    reading ? localDateTimeValue(new Date(reading.measuredAt)) : openedAt,
  )
  const [activity, setActivity] = useState<Activity | null>(reading?.activity ?? null)
  const [breathlessness, setBreathlessness] = useState<Breathlessness | null>(reading?.breathlessness ?? null)
  const [oxygenInUse, setOxygenInUse] = useState<boolean | null>(reading?.oxygenInUse ?? null)
  const [error, setError] = useState<string | null>(null)
  const [busy, setBusy] = useState(false)
  const [confirmingDelete, setConfirmingDelete] = useState(false)

  async function confirmDelete() {
    if (!reading) return
    setBusy(true)
    setError(null)
    const result = await deleteReading(reading.id)
    setBusy(false)
    if (result.ok) {
      onDeleted?.()
    } else {
      setConfirmingDelete(false)
      setError(result.message)
    }
  }

  if (reading && confirmingDelete) {
    return (
      <main className="screen">
        <h1>정말 지울까요?</h1>
        <p className="delete-warning">지운 기록은 되살릴 수 없어요.</p>
        <button type="button" className="danger" onClick={confirmDelete} disabled={busy}>
          {busy ? '지우는 중이에요…' : '네, 지울게요'}
        </button>
        <button type="button" className="secondary" onClick={() => setConfirmingDelete(false)} disabled={busy}>
          아니요, 안 지울게요
        </button>
      </main>
    )
  }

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
    }, reading?.id)
    setBusy(false)
    if (result.ok) onSaved()
    else setError(result.message)
  }

  return (
    <main className="screen">
      <h1>{reading ? '기록 고치기' : '직접 입력'}</h1>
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
        {reading && (
          <button type="button" className="danger-outline" onClick={() => setConfirmingDelete(true)} disabled={busy}>
            이 기록 지우기
          </button>
        )}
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
