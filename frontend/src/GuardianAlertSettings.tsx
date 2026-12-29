import { useEffect, useState } from 'react'
import { currentSubscription, notificationsSupported, turnOnHere } from './reminderApi'

type Status = { enabled: boolean; devices: number; publicKey: string }

type Message = { text: string; error: boolean }

async function call<T>(method: string, url: string, body?: unknown): Promise<{ ok: true; value: T } | { ok: false; message: string }> {
  try {
    const res = await fetch(url, {
      method,
      headers: body === undefined ? undefined : { 'Content-Type': 'application/json' },
      body: body === undefined ? undefined : JSON.stringify(body),
    })
    const json = await res.json().catch(() => null)
    if (res.ok) return { ok: true, value: json as T }
    return { ok: false, message: json?.message ?? '잠시 뒤 다시 해 주세요.' }
  } catch {
    return { ok: false, message: '인터넷 연결을 확인한 뒤 다시 해 주세요.' }
  }
}

const INSTALLED_APP = '휴대폰 홈 화면에 설치한 산소일기 앱에서 관리자로 로그인한 뒤 켜 주세요.'

/** 보호자 알림 on the admin screen: hear on the admin's phone when an account has had no readings since yesterday. */
export function GuardianAlertSettings() {
  const [status, setStatus] = useState<Status | null>(null)
  const [here, setHere] = useState(false)
  const [loadError, setLoadError] = useState(false)
  const [busy, setBusy] = useState(false)
  const [message, setMessage] = useState<Message | null>(null)

  useEffect(() => {
    let cancelled = false
    Promise.all([call<Status>('GET', '/api/admin/guardian-alert'), currentSubscription()]).then(([result, subscription]) => {
      if (cancelled) return
      if (result.ok) setStatus(result.value)
      else setLoadError(true)
      setHere(subscription !== null)
    })
    return () => {
      cancelled = true
    }
  }, [])

  if (!status) {
    return (
      <section className="settings-card" aria-labelledby="guardian-title">
        <h2 id="guardian-title">보호자 알림</h2>
        {loadError ? <p className="error">보호자 알림 설정을 불러오지 못했어요.</p> : <p className="hint">불러오는 중이에요…</p>}
      </section>
    )
  }
  const current = status

  /** Makes this phone receive notifications. False (with a message shown) when it could not. */
  async function receiveHere(): Promise<boolean> {
    if (!notificationsSupported()) {
      setMessage({ text: `이 화면에서는 알림을 받을 수 없어요. ${INSTALLED_APP}`, error: true })
      return false
    }
    const result = await turnOnHere(current.publicKey)
    if (result.ok) {
      setHere(true)
      return true
    }
    if (result.reason === 'denied')
      setMessage({ text: '알림이 막혀 있어요. 산소일기 앱 아이콘을 길게 누르고 → 애플리케이션 정보 → 알림에서 켜 주세요.', error: true })
    else if (result.reason === 'unavailable') setMessage({ text: INSTALLED_APP, error: true })
    else setMessage({ text: result.message ?? '알림을 켜지 못했어요. 잠시 뒤 다시 해 주세요.', error: true })
    return false
  }

  async function setEnabled(enabled: boolean) {
    const result = await call<Status>('PUT', '/api/admin/guardian-alert', { enabled })
    if (!result.ok) {
      setMessage({ text: result.message, error: true })
      return
    }
    setStatus(result.value)
    setMessage(
      enabled
        ? { text: '보호자 알림을 켰어요.', error: false }
        : { text: '보호자 알림을 껐어요. 이제 알림이 가지 않아요.', error: false },
    )
  }

  async function turnOn() {
    setBusy(true)
    setMessage(null)
    // This phone receives it unless another phone of the admin already does.
    if (!here && !(await receiveHere()) && current.devices === 0) {
      setBusy(false)
      return
    }
    await setEnabled(true)
    setBusy(false)
  }

  async function addThisPhone() {
    setBusy(true)
    setMessage(null)
    if (await receiveHere()) {
      const result = await call<Status>('GET', '/api/admin/guardian-alert')
      if (result.ok) setStatus(result.value)
      setMessage({ text: '이 기기로도 알림이 와요.', error: false })
    }
    setBusy(false)
  }

  async function turnOff() {
    setBusy(true)
    setMessage(null)
    await setEnabled(false)
    setBusy(false)
  }

  async function test() {
    setBusy(true)
    const result = await call<{ sent: number }>('POST', '/api/admin/guardian-alert/test')
    setBusy(false)
    if (!result.ok) setMessage({ text: result.message, error: true })
    else if (result.value.sent > 0) setMessage({ text: '알림을 보냈어요. 폰 맨 위를 확인해 보세요.', error: false })
    else setMessage({ text: '알림을 보내지 못했어요. 이 기기에서 알림을 다시 켜 주세요.', error: true })
  }

  return (
    <section className="settings-card" aria-labelledby="guardian-title">
      <h2 id="guardian-title">보호자 알림</h2>
      <p className="hint">
        내가 만든 계정에 어제부터 기록이 하나도 없으면, 낮 12시에 관리자 폰으로 알려 드려요. 기록이 들어올 때까지 하루 한 번
        알려요.
      </p>

      {!current.enabled && (
        <button type="button" className="primary" onClick={turnOn} disabled={busy}>
          보호자 알림 켜기
        </button>
      )}

      {current.enabled && (
        <>
          <p className="reminder-on">✓ 보호자 알림이 켜져 있어요</p>
          <p className="backup-line">
            알림 받는 기기: <strong>{current.devices}대</strong>
            {here && ' (이 기기 포함)'}
          </p>
          {current.devices === 0 && <p className="error">알림 받을 기기가 없어요. 이 기기에서 받기를 눌러 주세요.</p>}
          {!here && (
            <button type="button" className="secondary" onClick={addThisPhone} disabled={busy}>
              이 기기에서도 받기
            </button>
          )}
          <div className="button-pair">
            <button type="button" className="secondary small" disabled={busy || current.devices === 0} onClick={test}>
              시험 알림
            </button>
            <button type="button" className="secondary small" disabled={busy} onClick={turnOff}>
              알림 끄기
            </button>
          </div>
        </>
      )}

      {message && (
        <p className={message.error ? 'error' : 'saved-notice'} role={message.error ? 'alert' : 'status'}>
          {message.text}
        </p>
      )}
    </section>
  )
}
