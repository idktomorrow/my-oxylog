import { useEffect, useState } from 'react'
import { ACTIVITY_LABELS, BREATHLESSNESS_LABELS, fetchTodaysReadings, type Reading } from './api'
import { ReadingForm } from './ReadingForm'
import { ChartScreen } from './ChartScreen'

type View = 'home' | 'manualEntry' | 'chart'

export function HomeScreen({ onLogout }: { onLogout: () => void }) {
  const [view, setView] = useState<View>('home')
  const [readings, setReadings] = useState<Reading[] | null>(null)
  const [loadError, setLoadError] = useState(false)
  const [savedNotice, setSavedNotice] = useState(false)

  async function loadToday() {
    try {
      setReadings(await fetchTodaysReadings())
      setLoadError(false)
    } catch {
      setLoadError(true)
    }
  }

  useEffect(() => {
    loadToday()
  }, [])

  useEffect(() => {
    if (!savedNotice) return
    const timer = setTimeout(() => setSavedNotice(false), 4000)
    return () => clearTimeout(timer)
  }, [savedNotice])

  if (view === 'chart') {
    return <ChartScreen onBack={() => setView('home')} />
  }

  if (view === 'manualEntry') {
    return (
      <ReadingForm
        onCancel={() => setView('home')}
        onSaved={() => {
          setView('home')
          setSavedNotice(true)
          loadToday()
        }}
      />
    )
  }

  return (
    <main className="screen">
      <h1>산소 기록</h1>
      {savedNotice && (
        <p className="saved-notice" role="status">
          저장됐어요
        </p>
      )}
      {/* Photo recognition comes in a later ticket; the button keeps its place on the screen. */}
      <button type="button" className="photo-button" disabled>
        사진 찍기
        <span className="photo-button-sub">곧 쓸 수 있어요</span>
      </button>
      <button type="button" className="secondary big" onClick={() => setView('manualEntry')}>
        직접 입력
      </button>
      <button type="button" className="secondary big" onClick={() => setView('chart')}>
        그래프 보기
      </button>

      <section className="today">
        <h2>오늘 측정 기록</h2>
        {loadError && <p className="error">기록을 불러오지 못했어요. 잠시 뒤 다시 열어 주세요.</p>}
        {readings !== null && readings.length === 0 && <p className="hint">오늘은 아직 기록이 없어요.</p>}
        {readings !== null && readings.length > 0 && (
          <ul className="reading-list">
            {readings.map((r) => (
              <ReadingRow key={r.id} reading={r} />
            ))}
          </ul>
        )}
      </section>

      <button type="button" className="secondary" onClick={onLogout}>
        로그아웃
      </button>
    </main>
  )
}

function ReadingRow({ reading }: { reading: Reading }) {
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
    <li className="reading-row">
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
    </li>
  )
}
