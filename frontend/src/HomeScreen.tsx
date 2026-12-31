import { useEffect, useRef, useState, type ChangeEvent } from 'react'
import {
  ACTIVITY_LABELS,
  BREATHLESSNESS_LABELS,
  fetchTodaysReadings,
  uploadPhoto,
  type PhotoUpload,
  type Reading,
} from './api'
import { ReadingForm } from './ReadingForm'
import { ChartScreen } from './ChartScreen'
import { CalendarScreen } from './CalendarScreen'
import { SettingsScreen } from './SettingsScreen'
import { useBackHandler } from './backNavigation'
import { Icon } from './Icon'
import { ownCalendar } from './calendarApi'

type View =
  | { kind: 'home' }
  | { kind: 'manualEntry' }
  | { kind: 'edit'; reading: Reading }
  | { kind: 'reading-photo' }
  | { kind: 'confirm'; photo: PhotoUpload; takenAt: Date | null }
  | { kind: 'chart' }
  | { kind: 'calendar' }
  | { kind: 'settings' }

/**
 * When the photo was taken, to prefill the reading's time: what the photo itself says, else the
 * file's date (a gallery photo keeps its own), never a time in the future. Null: use now.
 */
function photoTakenAt(upload: PhotoUpload, file: File): Date | null {
  const now = Date.now()
  if (upload.capturedAt) {
    const captured = new Date(upload.capturedAt)
    if (!Number.isNaN(captured.getTime()) && captured.getTime() <= now) return captured
  }
  if (file.lastModified > 0 && file.lastModified <= now) return new Date(file.lastModified)
  return null
}

export function HomeScreen({ onLogout }: { onLogout: () => void }) {
  const [view, setView] = useState<View>({ kind: 'home' })
  const [readings, setReadings] = useState<Reading[] | null>(null)
  const [loadError, setLoadError] = useState(false)
  const [notice, setNotice] = useState<string | null>(null)
  const [photoError, setPhotoError] = useState<string | null>(null)
  const cameraInput = useRef<HTMLInputElement>(null)
  const galleryInput = useRef<HTMLInputElement>(null)

  async function photoChosen(e: ChangeEvent<HTMLInputElement>) {
    const file = e.target.files?.[0]
    e.target.value = '' // so choosing the same photo again still triggers this
    if (!file) return
    setPhotoError(null)
    setView({ kind: 'reading-photo' })
    const result = await uploadPhoto(file)
    if (result.ok) {
      setView({ kind: 'confirm', photo: result.upload, takenAt: photoTakenAt(result.upload, file) })
    } else {
      setView({ kind: 'home' })
      setPhotoError(result.message)
    }
  }

  function showToday(today: Promise<Reading[]>) {
    today.then(
      (r) => {
        setReadings(r)
        setLoadError(false)
      },
      () => setLoadError(true),
    )
  }

  function loadToday() {
    showToday(fetchTodaysReadings())
  }

  useEffect(() => {
    showToday(fetchTodaysReadings())
  }, [])

  useEffect(() => {
    if (!notice) return
    const timer = setTimeout(() => setNotice(null), 4000)
    return () => clearTimeout(timer)
  }, [notice])

  if (view.kind === 'settings') {
    return <SettingsScreen onClose={() => setView({ kind: 'home' })} onLogout={onLogout} />
  }
  if (view.kind === 'chart') {
    return <ChartScreen onBack={() => setView({ kind: 'home' })} />
  }

  if (view.kind === 'calendar') {
    return (
      <CalendarScreen
        title="달력"
        source={ownCalendar}
        onBack={() => {
          setView({ kind: 'home' })
          loadToday() // a reading may have been fixed or deleted from the calendar
        }}
      />
    )
  }

  function backHome(message: string) {
    setView({ kind: 'home' })
    setNotice(message)
    loadToday()
  }

  if (view.kind === 'manualEntry') {
    return <ReadingForm onCancel={() => setView({ kind: 'home' })} onSaved={() => backHome('저장됐어요')} />
  }

  if (view.kind === 'reading-photo') {
    return <ReadingPhoto />
  }

  if (view.kind === 'confirm') {
    return (
      <ReadingForm
        key={view.photo.photoId}
        photo={view.photo}
        photoTakenAt={view.takenAt}
        onCancel={() => setView({ kind: 'home' })}
        onSaved={() => backHome('저장됐어요')}
      />
    )
  }

  if (view.kind === 'edit') {
    return (
      <ReadingForm
        key={view.reading.id}
        reading={view.reading}
        onCancel={() => setView({ kind: 'home' })}
        onSaved={() => backHome('고쳤어요')}
        onDeleted={() => backHome('지웠어요')}
      />
    )
  }

  return (
    <main className="screen">
      <header className="home-header">
        <p className="home-date">{todayText()}</p>
        <h1>산소일기</h1>
      </header>
      {notice && (
        <p className="saved-notice" role="status">
          {notice}
        </p>
      )}
      {photoError && (
        <p className="error" role="alert">
          {photoError}
        </p>
      )}
      {/* capture opens the camera directly; the gallery input lets an earlier photo be picked. */}
      <input ref={cameraInput} type="file" accept="image/*" capture="environment" hidden onChange={photoChosen} />
      <input ref={galleryInput} type="file" accept="image/*" hidden onChange={photoChosen} />
      <button type="button" className="photo-button" onClick={() => cameraInput.current?.click()}>
        <Icon name="camera" size={52} />
        사진 찍기
        <span className="photo-button-sub">측정기 화면을 찍어 주세요</span>
      </button>
      <div className="button-pair">
        <button type="button" className="secondary tile" onClick={() => galleryInput.current?.click()}>
          <Icon name="album" />
          앨범에서 고르기
        </button>
        <button type="button" className="secondary tile" onClick={() => setView({ kind: 'manualEntry' })}>
          <Icon name="pencil" />
          직접 입력
        </button>
      </div>

      <section className="today-card">
        <h2>오늘 기록</h2>
        {loadError && <p className="error">기록을 불러오지 못했어요. 잠시 뒤 다시 열어 주세요.</p>}
        {readings !== null && readings.length === 0 && <p className="hint">오늘은 아직 기록이 없어요.</p>}
        {readings !== null && readings.length > 0 && (
          <>
            <ul className="reading-list">
              {readings.map((r) => (
                <ReadingRow key={r.id} reading={r} onOpen={() => setView({ kind: 'edit', reading: r })} />
              ))}
            </ul>
            <p className="hint">기록을 누르면 고치거나 지울 수 있어요.</p>
          </>
        )}
      </section>

      <div className="button-pair">
        <button type="button" className="secondary icon-button" onClick={() => setView({ kind: 'calendar' })}>
          <Icon name="calendar" />
          달력
        </button>
        <button type="button" className="secondary icon-button" onClick={() => setView({ kind: 'chart' })}>
          <Icon name="chart" />
          그래프
        </button>
      </div>

      <button type="button" className="settings-button" onClick={() => setView({ kind: 'settings' })}>
        <Icon name="settings" size={24} />
        설정 · 글씨 크기
      </button>
    </main>
  )
}

function ReadingRow({ reading, onOpen }: { reading: Reading; onOpen: () => void }) {
  const time = new Date(reading.measuredAt).toLocaleTimeString('ko-KR', {
    hour: 'numeric',
    minute: '2-digit',
    timeZone: 'Asia/Seoul',
  })
  const extras = [
    reading.activity && ACTIVITY_LABELS[reading.activity],
    reading.breathlessness && BREATHLESSNESS_LABELS[reading.breathlessness],
    reading.oxygenInUse === true ? '산소 켬' : reading.oxygenInUse === false ? '산소 끔' : null,
  ].filter(Boolean)
  return (
    <li>
      <button type="button" className="reading-row today-row" onClick={onOpen}>
        <div className="reading-time">{time}</div>
        <div className="reading-vitals">
          <span>
            산소 <strong>{reading.spo2}</strong>%
          </span>
          <span>
            맥박 <strong>{reading.pulse}</strong>
          </span>
          {reading.pi !== null && (
            <span>
              PI <strong>{reading.pi}</strong>
            </span>
          )}
        </div>
        {extras.length > 0 && <div className="reading-extras">{extras.join(' · ')}</div>}
        {reading.memo && <div className="reading-memo">메모: {reading.memo}</div>}
        <span className="today-row-chevron">
          <Icon name="chevron" size={24} />
        </span>
      </button>
    </li>
  )
}

/** "12월 16일 수요일", in Korea's time. */
function todayText(): string {
  return new Date().toLocaleDateString('ko-KR', {
    month: 'long',
    day: 'numeric',
    weekday: 'long',
    timeZone: 'Asia/Seoul',
  })
}

/** While the photo is being read. The phone's back button does nothing here: the result is coming. */
function ReadingPhoto() {
  useBackHandler(() => {})
  return (
    <main className="screen center" aria-busy="true">
      <div className="spinner" aria-hidden="true" />
      <p className="reading-photo-text" role="status">
        읽는 중이에요
      </p>
      <p className="hint">잠시만 기다려 주세요.</p>
    </main>
  )
}
