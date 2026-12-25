import { BackButton } from './BackButton'
import { useEffect, useState, type ReactNode } from 'react'
import { ACTIVITY_LABELS, BREATHLESSNESS_LABELS, photoImageUrl, type Reading } from './api'
import {
  addMonths,
  deleteReadingPhoto,
  koreanToday,
  photoThumbnailUrl,
  type CalendarMonth,
  type CalendarSource,
} from './calendarApi'
import { ReadingForm } from './ReadingForm'
import './calendar.css'

const WEEKDAYS = ['일', '월', '화', '수', '목', '금', '토']

type View =
  | { kind: 'month' }
  | { kind: 'day'; date: string }
  | { kind: 'detail'; date: string; reading: Reading }
  | { kind: 'edit'; date: string; reading: Reading }

/** "2026-01" -> "2026년 1월" */
function monthTitle(month: string): string {
  const [y, m] = month.split('-')
  return `${y}년 ${Number(m)}월`
}

/** "2026-01-15" -> "1월 15일 (목)" */
function dayTitle(date: string): string {
  const [, m, d] = date.split('-')
  const weekday = WEEKDAYS[new Date(`${date}T00:00:00Z`).getUTCDay()]
  return `${Number(m)}월 ${Number(d)}일 (${weekday})`
}

function timeOf(reading: Reading): string {
  return new Date(reading.measuredAt).toLocaleTimeString('ko-KR', {
    hour: 'numeric',
    minute: '2-digit',
    timeZone: 'Asia/Seoul',
  })
}

/**
 * Monthly calendar (달력) → one day's readings → one reading in detail with its large photo.
 * `readOnly` (an admin looking at an account they made) hides everything that changes data.
 */
export function CalendarScreen({
  title,
  source,
  readOnly = false,
  onBack,
}: {
  title: string
  source: CalendarSource
  readOnly?: boolean
  onBack: () => void
}) {
  const thisMonth = koreanToday().slice(0, 7)
  const [month, setMonth] = useState(thisMonth)
  const [view, setView] = useState<View>({ kind: 'month' })
  const [notice, setNotice] = useState<string | null>(null)

  useEffect(() => {
    if (!notice) return
    const timer = setTimeout(() => setNotice(null), 4000)
    return () => clearTimeout(timer)
  }, [notice])

  const noticeLine = notice && (
    <p className="saved-notice" role="status">
      {notice}
    </p>
  )

  if (view.kind === 'edit') {
    const back = (message: string) => {
      setNotice(message)
      setView({ kind: 'day', date: view.date })
    }
    return (
      <ReadingForm
        key={view.reading.id}
        reading={view.reading}
        onCancel={() => setView({ kind: 'detail', date: view.date, reading: view.reading })}
        onSaved={() => back('고쳤어요')}
        onDeleted={() => back('지웠어요')}
      />
    )
  }

  if (view.kind === 'detail') {
    return (
      <ReadingDetail
        reading={view.reading}
        readOnly={readOnly}
        notice={noticeLine}
        onBack={() => setView({ kind: 'day', date: view.date })}
        onEdit={() => setView({ kind: 'edit', date: view.date, reading: view.reading })}
        onPhotoDeleted={() => {
          setNotice('사진을 지웠어요. 측정 기록은 남아 있어요.')
          setView({ kind: 'detail', date: view.date, reading: { ...view.reading, photoId: null } })
        }}
      />
    )
  }

  if (view.kind === 'day') {
    return (
      <DayReadings
        date={view.date}
        source={source}
        notice={noticeLine}
        onBack={() => setView({ kind: 'month' })}
        onOpen={(reading) => setView({ kind: 'detail', date: view.date, reading })}
      />
    )
  }

  return (
    <MonthGrid
      title={title}
      month={month}
      isThisMonth={month === thisMonth}
      source={source}
      onBack={onBack}
      onMonth={setMonth}
      onDay={(date) => setView({ kind: 'day', date })}
    />
  )
}

function MonthGrid({
  title,
  month,
  isThisMonth,
  source,
  onBack,
  onMonth,
  onDay,
}: {
  title: string
  month: string
  isThisMonth: boolean
  source: CalendarSource
  onBack: () => void
  onMonth: (month: string) => void
  onDay: (date: string) => void
}) {
  const [data, setData] = useState<CalendarMonth | null>(null)
  const [loadError, setLoadError] = useState(false)

  useEffect(() => {
    let cancelled = false
    setData(null)
    source
      .fetchMonth(month)
      .then((m) => {
        if (!cancelled) {
          setData(m)
          setLoadError(false)
        }
      })
      .catch(() => !cancelled && setLoadError(true))
    return () => {
      cancelled = true
    }
  }, [source, month])

  const [y, m] = month.split('-').map(Number)
  const firstWeekday = new Date(Date.UTC(y, m - 1, 1)).getUTCDay()
  const dayCount = new Date(Date.UTC(y, m, 0)).getUTCDate()
  const today = koreanToday()
  const byDate = new Map(data?.days.map((d) => [d.date, d]))
  const cells: (number | null)[] = [
    ...Array<null>(firstWeekday).fill(null),
    ...Array.from({ length: dayCount }, (_, i) => i + 1),
  ]

  return (
    <main className="screen calendar-screen">
      <BackButton onBack={onBack} />
      <h1>{title}</h1>

      <div className="month-nav">
        <button type="button" className="secondary" onClick={() => onMonth(addMonths(month, -1))} aria-label="이전 달">
          ‹ 이전 달
        </button>
        <h2 className="month-title">{monthTitle(month)}</h2>
        <button
          type="button"
          className="secondary"
          onClick={() => onMonth(addMonths(month, 1))}
          disabled={isThisMonth}
          aria-label="다음 달"
        >
          다음 달 ›
        </button>
      </div>

      {loadError && <p className="error">달력을 불러오지 못했어요. 잠시 뒤 다시 열어 주세요.</p>}
      {data !== null && data.days.length === 0 && <p className="hint">이 달에는 기록이 없어요.</p>}
      {data !== null && data.days.length > 0 && <p className="hint">사진이나 점이 있는 날을 누르면 그날 기록이 나와요.</p>}

      <div className="calendar-grid" role="grid" aria-label={monthTitle(month)}>
        {WEEKDAYS.map((w, i) => (
          <div key={w} className={`weekday${i === 0 ? ' sunday' : ''}`} role="columnheader">
            {w}
          </div>
        ))}
        {cells.map((day, i) => {
          if (day === null) return <div key={`blank-${i}`} className="calendar-cell blank" />
          const date = `${month}-${String(day).padStart(2, '0')}`
          const entry = byDate.get(date)
          const isToday = date === today
          const className = `calendar-cell${isToday ? ' today' : ''}${i % 7 === 0 ? ' sunday' : ''}`
          if (!entry) {
            return (
              <div key={date} className={className}>
                <span className="cell-day">{day}</span>
              </div>
            )
          }
          return (
            <button
              key={date}
              type="button"
              className={`${className} has-readings`}
              onClick={() => onDay(date)}
              aria-label={`${dayTitle(date)} 기록 ${entry.readingCount}개`}
            >
              <span className="cell-day">{day}</span>
              {entry.thumbnailPhotoId !== null ? (
                <img className="cell-thumb" src={photoThumbnailUrl(entry.thumbnailPhotoId)} alt="" loading="lazy" />
              ) : (
                <span className="cell-dot" aria-hidden="true" />
              )}
            </button>
          )
        })}
      </div>
    </main>
  )
}

function DayReadings({
  date,
  source,
  notice,
  onBack,
  onOpen,
}: {
  date: string
  source: CalendarSource
  notice: ReactNode
  onBack: () => void
  onOpen: (reading: Reading) => void
}) {
  const [readings, setReadings] = useState<Reading[] | null>(null)
  const [loadError, setLoadError] = useState(false)

  useEffect(() => {
    let cancelled = false
    source
      .fetchDay(date)
      .then((r) => {
        if (!cancelled) {
          setReadings(r)
          setLoadError(false)
        }
      })
      .catch(() => !cancelled && setLoadError(true))
    return () => {
      cancelled = true
    }
  }, [source, date])

  return (
    <main className="screen">
      <BackButton onBack={onBack} />
      <h1>{dayTitle(date)}</h1>
      {notice}
      {loadError && <p className="error">기록을 불러오지 못했어요. 잠시 뒤 다시 열어 주세요.</p>}
      {readings !== null && readings.length === 0 && <p className="hint">이 날은 기록이 없어요.</p>}
      {readings !== null && readings.length > 0 && <p className="hint">기록을 누르면 크게 볼 수 있어요.</p>}
      <ul className="reading-list">
        {readings?.map((r) => (
          <li key={r.id}>
            <button type="button" className="reading-row day-row" onClick={() => onOpen(r)}>
              {r.photoId !== null && <img className="day-row-thumb" src={photoThumbnailUrl(r.photoId)} alt="" loading="lazy" />}
              <div>
                <div className="reading-time">{timeOf(r)}</div>
                <div className="reading-vitals">
                  <span>
                    산소 <strong>{r.spo2}</strong>%
                  </span>
                  <span>
                    맥박 <strong>{r.pulse}</strong>
                  </span>
                </div>
                {r.memo && <div className="reading-memo">메모: {r.memo}</div>}
                <div className="reading-open">자세히 보기 ›</div>
              </div>
            </button>
          </li>
        ))}
      </ul>
    </main>
  )
}

function ReadingDetail({
  reading,
  readOnly,
  notice,
  onBack,
  onEdit,
  onPhotoDeleted,
}: {
  reading: Reading
  readOnly: boolean
  notice: ReactNode
  onBack: () => void
  onEdit: () => void
  onPhotoDeleted: () => void
}) {
  const [confirming, setConfirming] = useState(false)
  const [busy, setBusy] = useState(false)
  const [error, setError] = useState<string | null>(null)

  async function deletePhoto() {
    setBusy(true)
    setError(null)
    const result = await deleteReadingPhoto(reading.id)
    setBusy(false)
    setConfirming(false)
    if (result.ok) onPhotoDeleted()
    else setError(result.message)
  }

  if (confirming) {
    return (
      <main className="screen">
        <BackButton onBack={() => setConfirming(false)} disabled={busy} />
        <h1>정말 지울까요?</h1>
        <p className="delete-warning">사진만 지워요. 숫자와 기록은 그대로 남아요. 지운 사진은 되살릴 수 없어요.</p>
        <button type="button" className="danger" onClick={deletePhoto} disabled={busy}>
          {busy ? '지우는 중이에요…' : '네, 사진을 지울게요'}
        </button>
        <button type="button" className="secondary" onClick={() => setConfirming(false)} disabled={busy}>
          아니요, 안 지울게요
        </button>
      </main>
    )
  }

  const notRecorded = '기록 안 함'
  const date = new Date(reading.measuredAt).toLocaleDateString('sv-SE', { timeZone: 'Asia/Seoul' })

  return (
    <main className="screen">
      <BackButton onBack={onBack} />
      <h1>
        {dayTitle(date)} {timeOf(reading)}
      </h1>
      {notice}
      {error && (
        <p className="error" role="alert">
          {error}
        </p>
      )}

      {reading.photoId !== null ? (
        <a className="detail-photo" href={photoImageUrl(reading.photoId)} target="_blank" rel="noreferrer">
          <img src={photoImageUrl(reading.photoId)} alt="찍은 측정기 화면" />
        </a>
      ) : (
        <p className="hint">사진이 없는 기록이에요.</p>
      )}

      <dl className="detail-fields">
        <div>
          <dt>산소포화도</dt>
          <dd>
            <strong>{reading.spo2}</strong>%
          </dd>
        </div>
        <div>
          <dt>맥박</dt>
          <dd>
            <strong>{reading.pulse}</strong>
          </dd>
        </div>
        <div>
          <dt>PI</dt>
          <dd>{reading.pi !== null ? <strong>{reading.pi}</strong> : notRecorded}</dd>
        </div>
        <div>
          <dt>상황</dt>
          <dd>{reading.activity ? ACTIVITY_LABELS[reading.activity] : notRecorded}</dd>
        </div>
        <div>
          <dt>숨참 정도</dt>
          <dd>{reading.breathlessness ? BREATHLESSNESS_LABELS[reading.breathlessness] : notRecorded}</dd>
        </div>
        <div>
          <dt>산소 착용</dt>
          <dd>{reading.oxygenInUse === true ? '켬' : reading.oxygenInUse === false ? '끔' : notRecorded}</dd>
        </div>
        <div className="detail-memo">
          <dt>메모</dt>
          <dd>{reading.memo ?? notRecorded}</dd>
        </div>
      </dl>

      {!readOnly && (
        <>
          <button type="button" className="secondary big" onClick={onEdit}>
            고치기 · 지우기
          </button>
          {reading.photoId !== null && (
            <button type="button" className="danger-outline" onClick={() => setConfirming(true)}>
              사진만 지우기
            </button>
          )}
        </>
      )}
    </main>
  )
}
