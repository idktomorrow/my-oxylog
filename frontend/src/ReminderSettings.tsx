import { useEffect, useState } from 'react'
import {
  currentSubscription,
  fetchReminderSettings,
  notificationsSupported,
  saveReminderTimes,
  sendTestReminder,
  timeLabel,
  turnOffHere,
  turnOnHere,
} from './reminderApi'

const MAX_TIMES = 6
const FIRST_TIMES = ['09:00', '21:00']

type State =
  | { kind: 'loading' }
  | { kind: 'unsupported' }
  | { kind: 'ready'; on: boolean; times: string[]; publicKey: string }

/** 기록 알림 in 설정: turn notifications on for this phone and choose the times. */
export function ReminderSettings() {
  const [state, setState] = useState<State>({ kind: 'loading' })
  const [busy, setBusy] = useState(false)
  const [message, setMessage] = useState<{ text: string; error: boolean } | null>(null)
  const [blocked, setBlocked] = useState(false)

  useEffect(() => {
    let cancelled = false
    async function load() {
      if (!notificationsSupported()) {
        if (!cancelled) setState({ kind: 'unsupported' })
        return
      }
      const [settings, subscription] = await Promise.all([fetchReminderSettings(), currentSubscription()])
      if (cancelled) return
      if (!settings.ok) {
        setMessage({ text: settings.message, error: true })
        return
      }
      setState({ kind: 'ready', on: subscription !== null, times: settings.value.times, publicKey: settings.value.publicKey })
    }
    load()
    return () => {
      cancelled = true
    }
  }, [])

  if (state.kind === 'loading') {
    return (
      <section className="settings-card" aria-labelledby="reminder-title">
        <h2 id="reminder-title">기록 알림</h2>
        {message ? <p className="error">{message.text}</p> : <p className="hint">불러오는 중이에요…</p>}
      </section>
    )
  }
  if (state.kind === 'unsupported') {
    return (
      <section className="settings-card" aria-labelledby="reminder-title">
        <h2 id="reminder-title">기록 알림</h2>
        <p className="hint">이 화면에서는 알림을 쓸 수 없어요. 홈 화면에 설치한 산소일기 앱에서 켜 주세요.</p>
      </section>
    )
  }

  const ready = state

  async function saveTimes(times: string[]) {
    const sorted = [...new Set(times)].sort()
    setBusy(true)
    const result = await saveReminderTimes(sorted)
    setBusy(false)
    if (result.ok) {
      setState({ ...ready, times: result.value.times })
      setMessage(null)
    } else {
      setMessage({ text: result.message, error: true })
    }
  }

  async function turnOn() {
    setBusy(true)
    setMessage(null)
    setBlocked(false)
    const result = await turnOnHere(ready.publicKey)
    if (!result.ok) {
      setBusy(false)
      if (result.reason === 'denied') setBlocked(true)
      else if (result.reason === 'unavailable')
        setMessage({ text: '홈 화면에 설치한 산소일기 앱에서 켜 주세요.', error: true })
      else setMessage({ text: result.message ?? '알림을 켜지 못했어요. 잠시 뒤 다시 해 주세요.', error: true })
      return
    }
    let times = ready.times
    if (times.length === 0) {
      const saved = await saveReminderTimes(FIRST_TIMES)
      if (saved.ok) times = saved.value.times
    }
    setBusy(false)
    setState({ ...ready, on: true, times })
    setMessage({ text: '알림을 켰어요.', error: false })
  }

  async function turnOff() {
    setBusy(true)
    await turnOffHere()
    setBusy(false)
    setState({ ...ready, on: false })
    setMessage({ text: '이 폰에서는 알림이 오지 않아요.', error: false })
  }

  async function test() {
    setBusy(true)
    const result = await sendTestReminder()
    setBusy(false)
    if (!result.ok) setMessage({ text: result.message, error: true })
    else if (result.value.sent > 0) setMessage({ text: '알림을 보냈어요. 폰 맨 위를 확인해 보세요.', error: false })
    else setMessage({ text: '알림을 보내지 못했어요. 알림을 껐다가 다시 켜 주세요.', error: true })
  }

  return (
    <section className="settings-card" aria-labelledby="reminder-title">
      <h2 id="reminder-title">기록 알림</h2>
      {!ready.on && (
        <>
          <p className="hint">정한 시간에 "산소를 잴 시간이에요" 하고 알려 드려요.</p>
          <button type="button" className="primary" onClick={turnOn} disabled={busy}>
            알림 켜기
          </button>
        </>
      )}

      {ready.on && (
        <>
          <p className="reminder-on">✓ 이 폰으로 알림이 와요</p>
          <ul className="reminder-times">
            {ready.times.map((t) => (
              <li key={t} className="reminder-time">
                {/* the big label is what shows; the time input over it, invisible, opens the phone's picker */}
                <label className="reminder-time-field">
                  <span aria-hidden="true">{timeLabel(t)}</span>
                  <input
                    type="time"
                    aria-label={`알림 시간 ${timeLabel(t)}`}
                    value={t}
                    disabled={busy}
                    onClick={(e) => e.currentTarget.showPicker?.()}
                    onChange={(e) => e.target.value && saveTimes(ready.times.map((x) => (x === t ? e.target.value : x)))}
                  />
                </label>
                <button
                  type="button"
                  className="secondary small"
                  disabled={busy}
                  onClick={() => saveTimes(ready.times.filter((x) => x !== t))}
                  aria-label={`${timeLabel(t)} 알림 지우기`}
                >
                  지우기
                </button>
              </li>
            ))}
          </ul>
          {ready.times.length === 0 && <p className="hint">알림 시간이 없어요. 시간을 더해 주세요.</p>}
          {ready.times.length < MAX_TIMES && (
            <button type="button" className="secondary" disabled={busy} onClick={() => saveTimes([...ready.times, nextTime(ready.times)])}>
              + 시간 더하기
            </button>
          )}
          <p className="hint">시간을 누르면 바꿀 수 있어요. 알림 전 1시간 안에 기록했으면 알림은 오지 않아요.</p>
          <div className="button-pair">
            <button type="button" className="secondary small" disabled={busy} onClick={test}>
              시험 알림
            </button>
            <button type="button" className="secondary small" disabled={busy} onClick={turnOff}>
              알림 끄기
            </button>
          </div>
        </>
      )}

      {blocked && (
        <p className="error" role="alert">
          알림이 막혀 있어요. 산소일기 앱 아이콘을 길게 누르고 → 애플리케이션 정보 → 알림에서 켜 주세요.
        </p>
      )}
      {message && (
        <p className={message.error ? 'error' : 'saved-notice'} role={message.error ? 'alert' : 'status'}>
          {message.text}
        </p>
      )}
    </section>
  )
}

/** A time not taken yet, starting at noon, on the hour. */
function nextTime(times: string[]): string {
  for (let h = 12; h < 36; h++) {
    const t = `${String(h % 24).padStart(2, '0')}:00`
    if (!times.includes(t)) return t
  }
  return '12:00'
}
