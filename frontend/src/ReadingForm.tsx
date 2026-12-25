import { BackButton } from './BackButton'
import { useState, type FormEvent } from 'react'
import {
  ACTIVITY_LABELS,
  BREATHLESSNESS_LABELS,
  deleteReading,
  photoImageUrl,
  saveReading,
  type PhotoUpload,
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
 * deleted). With `photo` (just uploaded) the photo is shown beside the numbers the AI read, so they
 * can be checked and fixed before saving; if nothing was read, the numbers are typed in by hand and
 * the photo is still attached. Vitals and time are needed; everything else may stay empty.
 */
export function ReadingForm({
  reading,
  photo,
  photoTakenAt,
  onSaved,
  onDeleted,
  onCancel,
}: {
  reading?: Reading
  photo?: PhotoUpload
  /** When the photo was taken (never in the future); the time starts there instead of now. */
  photoTakenAt?: Date | null
  onSaved: () => void
  onDeleted?: () => void
  onCancel: () => void
}) {
  const recognized = photo?.status === 'RECOGNIZED' ? photo : null
  const initial = (saved: number | null | undefined, read: number | null | undefined) =>
    saved != null ? String(saved) : read != null ? String(read) : ''
  const [spo2, setSpo2] = useState(initial(reading?.spo2, recognized?.spo2))
  const [pulse, setPulse] = useState(initial(reading?.pulse, recognized?.pulse))
  const [pi, setPi] = useState(initial(reading?.pi, recognized?.pi))
  const [photoEnlarged, setPhotoEnlarged] = useState(false)
  const [openedAt] = useState(() => localDateTimeValue(new Date()))
  const [measuredAt, setMeasuredAt] = useState(() =>
    reading
      ? localDateTimeValue(new Date(reading.measuredAt))
      : photoTakenAt && photoTakenAt.getTime() <= Date.now()
        ? localDateTimeValue(photoTakenAt)
        : openedAt,
  )
  const [activity, setActivity] = useState<Activity | null>(reading?.activity ?? null)
  const [breathlessness, setBreathlessness] = useState<Breathlessness | null>(reading?.breathlessness ?? null)
  const [oxygenInUse, setOxygenInUse] = useState<boolean | null>(reading?.oxygenInUse ?? null)
  const [memo, setMemo] = useState(reading?.memo ?? '')
  const [error, setError] = useState<string | null>(null)
  const [busy, setBusy] = useState(false)
  const [confirmingDelete, setConfirmingDelete] = useState(false)
  const [changingTime, setChangingTime] = useState(false)
  // The optional details stay folded away unless this reading already has some.
  const [showMore, setShowMore] = useState(
    reading != null &&
      (reading.activity != null || reading.breathlessness != null || reading.oxygenInUse != null || reading.memo != null),
  )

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
        <BackButton onBack={() => setConfirmingDelete(false)} disabled={busy} />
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
    const spo2Value = toNumberOrNull(spo2)
    const pulseValue = toNumberOrNull(pulse)
    for (const [name, value] of [['산소포화도는', spo2Value], ['맥박은', pulseValue]] as const) {
      if (value !== null && !Number.isInteger(value)) {
        setError(`${name} 점 없이 숫자만 넣어 주세요. 예: 95`)
        return
      }
    }
    const piValue = toNumberOrNull(pi)
    if (Number.isNaN(piValue)) {
      setError('PI는 숫자로 넣어 주세요. 모르면 비워 두세요.')
      return
    }
    setBusy(true)
    setError(null)
    const result = await saveReading({
      // The server checks the ranges and explains any problem in plain words.
      spo2: spo2Value,
      pulse: pulseValue,
      pi: piValue,
      measuredAt: measuredAt ? new Date(measuredAt).toISOString() : null,
      activity,
      breathlessness,
      oxygenInUse,
      memo: memo.trim() || null,
      ...(photo && !reading ? { photoId: photo.photoId } : {}),
    }, reading?.id)
    setBusy(false)
    if (result.ok) onSaved()
    else setError(result.message)
  }

  return (
    <main className="screen">
      <BackButton onBack={onCancel} disabled={busy} />
      <h1>{reading ? '기록 고치기' : recognized ? '이 숫자가 맞나요?' : '직접 입력'}</h1>
      {photo && photo.status !== 'RECOGNIZED' && (
        <p className="photo-failed" role="status">
          {photo.message}
        </p>
      )}
      {recognized && <p className="hint">사진과 비교해 보고, 다르면 고쳐 주세요.</p>}
      <form onSubmit={submit} noValidate>
        {photo && (
          <button
            type="button"
            className={photoEnlarged ? 'confirm-photo enlarged' : 'confirm-photo'}
            onClick={() => setPhotoEnlarged(!photoEnlarged)}
            aria-label={photoEnlarged ? '사진 작게 보기' : '사진 크게 보기'}
          >
            <img src={photoImageUrl(photo.photoId)} alt="찍은 측정기 화면" />
            <span className="confirm-photo-hint">{photoEnlarged ? '눌러서 작게' : '사진을 누르면 크게 보여요'}</span>
          </button>
        )}
        <VitalStepper id="spo2" label="산소포화도" unit="%" value={spo2} onChange={setSpo2} max={100} />
        <VitalStepper id="pulse" label="맥박" unit="회" value={pulse} onChange={setPulse} max={300} />

        {changingTime ? (
          <>
            <label htmlFor="measuredAt">잰 시각</label>
            <input
              id="measuredAt"
              type="datetime-local"
              value={measuredAt}
              max={openedAt}
              onChange={(e) => setMeasuredAt(e.target.value)}
            />
          </>
        ) : (
          <div className="time-card">
            <div>
              <div className="time-label">잰 시각</div>
              <strong className="time-value">{timeText(measuredAt)}</strong>
            </div>
            <button type="button" className="secondary small" onClick={() => setChangingTime(true)}>
              바꾸기
            </button>
          </div>
        )}

        <button
          type="button"
          className="more-toggle"
          aria-expanded={showMore}
          onClick={() => setShowMore(!showMore)}
        >
          <span>{showMore ? '▴ 더 적기 접기' : '▾ 더 적기 (안 해도 돼요)'}</span>
          {!showMore && (
            <span className="more-toggle-sub">{pi.trim() ? `PI ${pi.trim()}` : 'PI'} · 상황 · 숨참 정도 · 산소 착용 · 메모</span>
          )}
        </button>
        {showMore && (
          <>
            <label htmlFor="pi">PI</label>
            <input id="pi" className="pi-input" inputMode="decimal" placeholder="몰라도 돼요" value={pi} onChange={(e) => setPi(e.target.value)} />
            <ChoiceGroup label="상황" labels={ACTIVITY_LABELS} value={activity} onChange={setActivity} />
            <ChoiceGroup label="숨참 정도" labels={BREATHLESSNESS_LABELS} value={breathlessness} onChange={setBreathlessness} />
            <ChoiceGroup
              label="산소 착용"
              labels={{ on: '켬', off: '끔' }}
              value={oxygenInUse === null ? null : oxygenInUse ? 'on' : 'off'}
              onChange={(v) => setOxygenInUse(v === null ? null : v === 'on')}
            />
            <label htmlFor="memo">메모</label>
            <textarea
              id="memo"
              className="memo-input"
              rows={3}
              maxLength={200}
              placeholder="예: 계단 올라온 직후"
              value={memo}
              onChange={(e) => setMemo(e.target.value)}
            />
          </>
        )}

        {reading && (
          <button type="button" className="danger-outline" onClick={() => setConfirmingDelete(true)} disabled={busy}>
            이 기록 지우기
          </button>
        )}

        {/* Always in view at the bottom of the screen, however long the form is. */}
        <div className="save-bar">
          {error && (
            <p className="error" role="alert">
              {error}
            </p>
          )}
          <button type="submit" className="primary save-button" disabled={busy}>
            {busy ? '저장하는 중이에요…' : reading ? '고친 내용 저장' : recognized ? '맞아요, 저장할게요' : '저장'}
          </button>
        </div>
      </form>
    </main>
  )
}

/**
 * One number in a big card: typed in, or nudged by one with − and +, which is easier than the
 * keyboard for the small fixes a misread photo usually needs. − and + wait until there is a number.
 */
function VitalStepper({
  id,
  label,
  unit,
  value,
  onChange,
  max,
}: {
  id: string
  label: string
  unit: string
  value: string
  onChange: (value: string) => void
  max: number
}) {
  const n = Number(value.trim())
  const isWhole = value.trim() !== '' && Number.isInteger(n)
  const step = (by: number) => onChange(String(Math.min(max, Math.max(0, n + by))))
  return (
    <div className="vital-card">
      <label htmlFor={id}>{label}</label>
      <div className="vital-stepper">
        <button type="button" className="step-button" onClick={() => step(-1)} disabled={!isWhole || n <= 0} aria-label={`${label} 1 내리기`}>
          −
        </button>
        <span className="vital-value">
          <input id={id} className="vital-input" inputMode="numeric" value={value} onChange={(e) => onChange(e.target.value)} />
          <span className="vital-unit">{unit}</span>
        </span>
        <button type="button" className="step-button" onClick={() => step(1)} disabled={!isWhole || n >= max} aria-label={`${label} 1 올리기`}>
          +
        </button>
      </div>
    </div>
  )
}

/** "오늘 오후 3:05" or "12월 14일 오후 3:05", from a datetime-local value. */
function timeText(value: string): string {
  const date = new Date(value)
  if (Number.isNaN(date.getTime())) return '정하지 않음'
  const time = date.toLocaleTimeString('ko-KR', { hour: 'numeric', minute: '2-digit' })
  const today = new Date()
  if (date.toDateString() === today.toDateString()) return `오늘 ${time}`
  const yesterday = new Date(today)
  yesterday.setDate(today.getDate() - 1)
  if (date.toDateString() === yesterday.toDateString()) return `어제 ${time}`
  return `${date.getMonth() + 1}월 ${date.getDate()}일 ${time}`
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
