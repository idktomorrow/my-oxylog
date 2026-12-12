import { useEffect, useState } from 'react'
import { ACTIVITY_LABELS, BREATHLESSNESS_LABELS, fetchTodaysReadings, type Reading } from './api'
import { ReadingForm } from './ReadingForm'
import { ChartScreen } from './ChartScreen'

type View = { kind: 'home' } | { kind: 'manualEntry' } | { kind: 'edit'; reading: Reading } | { kind: 'chart' }

export function HomeScreen({ onLogout }: { onLogout: () => void }) {
  const [view, setView] = useState<View>({ kind: 'home' })
  const [readings, setReadings] = useState<Reading[] | null>(null)
  const [loadError, setLoadError] = useState(false)
  const [notice, setNotice] = useState<string | null>(null)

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
    if (!notice) return
    const timer = setTimeout(() => setNotice(null), 4000)
    return () => clearTimeout(timer)
  }, [notice])

  if (view.kind === 'chart') {
    return <ChartScreen onBack={() => setView({ kind: 'home' })} />
  }

  function backHome(message: string) {
    setView({ kind: 'home' })
    setNotice(message)
    loadToday()
  }

  if (view.kind === 'manualEntry') {
    return <ReadingForm onCancel={() => setView({ kind: 'home' })} onSaved={() => backHome('저장됐어요')} />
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
      <h1>산소 기록</h1>
      {notice && (
        <p className="saved-notice" role="status">
          {notice}
        </p>
      )}
      {/* Photo recognition comes in a later ticket; the button keeps its place on the screen. */}
      <button type="button" className="photo-button" disabled>
        사진 찍기
        <span className="photo-button-sub">곧 쓸 수 있어요</span>
      </button>
      <button type="button" className="secondary big" onClick={() => setView({ kind: 'manualEntry' })}>
        직접 입력
      </button>
      <button type="button" className="secondary big" onClick={() => setView({ kind: 'chart' })}>
        그래프 보기
      </button>

      <section className="today">
        <h2>오늘 측정 기록</h2>
        {loadError && <p className="error">기록을 불러오지 못했어요. 잠시 뒤 다시 열어 주세요.</p>}
        {readings !== null && readings.length === 0 && <p className="hint">오늘은 아직 기록이 없어요.</p>}
        {readings !== null && readings.length > 0 && (
          <>
            <p className="hint">기록을 누르면 고치거나 지울 수 있어요.</p>
            <ul className="reading-list">
              {readings.map((r) => (
                <ReadingRow key={r.id} reading={r} onOpen={() => setView({ kind: 'edit', reading: r })} />
              ))}
            </ul>
          </>
        )}
      </section>

      <button type="button" className="secondary" onClick={onLogout}>
        로그아웃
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
      <button type="button" className="reading-row" onClick={onOpen}>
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
        <div className="reading-open">고치기 · 지우기 ›</div>
      </button>
    </li>
  )
}
