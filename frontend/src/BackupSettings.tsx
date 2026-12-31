import { useEffect, useState } from 'react'

type Status = {
  googleReady: boolean
  connectAt: string
  connected: boolean
  googleEmail: string | null
  enabled: boolean
  running: boolean
  lastSuccessAt: string | null
  lastFileName: string | null
  lastError: string | null
  keep: number
}

type Message = { text: string; error: boolean }

async function call(method: string, url: string, body?: unknown): Promise<{ ok: true; value: unknown } | { ok: false; message: string }> {
  try {
    const res = await fetch(url, {
      method,
      headers: body === undefined ? undefined : { 'Content-Type': 'application/json' },
      body: body === undefined ? undefined : JSON.stringify(body),
    })
    const json = await res.json().catch(() => null)
    if (res.ok) return { ok: true, value: json }
    return { ok: false, message: json?.message ?? '잠시 뒤 다시 해 주세요.' }
  } catch {
    return { ok: false, message: '인터넷 연결을 확인한 뒤 다시 해 주세요.' }
  }
}

/** Google's answer comes back as ?backup=connected|failed. */
function messageFromAddress(): Message | null {
  const result = new URLSearchParams(window.location.search).get('backup')
  if (!result) return null
  return result === 'connected'
    ? { text: '구글 드라이브를 연결했어요.', error: false }
    : { text: '구글 드라이브를 연결하지 못했어요. 다시 해 주세요.', error: true }
}

function when(iso: string) {
  return new Date(iso).toLocaleString('ko-KR', {
    month: 'long', day: 'numeric', weekday: 'short', hour: 'numeric', minute: '2-digit',
  })
}

/** 자동 백업 on the admin screen: connect Google Drive, turn daily backups on or off. */
export function BackupSettings() {
  const [status, setStatus] = useState<Status | null>(null)
  const [loadError, setLoadError] = useState(false)
  const [busy, setBusy] = useState(false)
  const [message, setMessage] = useState<Message | null>(messageFromAddress)

  function show(result: Awaited<ReturnType<typeof call>>) {
    if (result.ok) {
      setStatus(result.value as Status)
      setLoadError(false)
    } else {
      setLoadError(true)
    }
  }

  async function load() {
    show(await call('GET', '/api/admin/backup'))
  }

  useEffect(() => {
    call('GET', '/api/admin/backup').then(show)
    // Clean the address, so a reload does not show Google's answer again.
    if (window.location.search.includes('backup=')) window.history.replaceState(null, '', window.location.pathname)
  }, [])

  // While a backup runs, look again every two seconds.
  useEffect(() => {
    if (!status?.running) return
    const timer = setTimeout(load, 2000)
    return () => clearTimeout(timer)
  }, [status])

  async function act(method: string, url: string, body?: unknown, done?: string) {
    setBusy(true)
    setMessage(null)
    const result = await call(method, url, body)
    setBusy(false)
    if (!result.ok) {
      setMessage({ text: result.message, error: true })
      return null
    }
    if (done) setMessage({ text: done, error: false })
    const value = result.value as Partial<Status> | null
    if (value && 'connected' in value) setStatus(value as Status)
    else await load()
    return result.value
  }

  async function connect() {
    const value = (await act('POST', '/api/admin/backup/google')) as { url?: string } | null
    if (value?.url) window.location.href = value.url
  }

  if (!status) {
    return (
      <section className="settings-card" aria-labelledby="backup-title">
        <h2 id="backup-title">자동 백업</h2>
        {loadError ? <p className="error">백업 설정을 불러오지 못했어요.</p> : <p className="hint">불러오는 중이에요…</p>}
      </section>
    )
  }

  const here = window.location.origin === status.connectAt

  return (
    <section className="settings-card" aria-labelledby="backup-title">
      <h2 id="backup-title">자동 백업</h2>
      <p className="hint">
        매일 새벽 3시에 모든 계정의 기록과 사진을 구글 드라이브의 "산소일기 백업" 폴더에 저장해요. 최근 {status.keep}개만 남겨요.
      </p>

      {!status.googleReady ? (
        <p className="error">구글 연결 준비가 아직 안 됐어요. 설명서(README)의 "자동 백업 준비"를 먼저 해 주세요.</p>
      ) : status.connected ? (
        <>
          <p className="backup-line">
            <strong>구글 드라이브</strong> 연결됨 · {status.googleEmail ?? '구글 계정'}
          </p>
          <p className="backup-line">
            <strong>자동 백업</strong> {status.enabled ? '켜져 있어요' : '꺼져 있어요'}
          </p>
          {status.enabled ? (
            <button type="button" className="secondary" disabled={busy} onClick={() => act('PUT', '/api/admin/backup', { enabled: false }, '자동 백업을 껐어요.')}>
              자동 백업 끄기
            </button>
          ) : (
            <button type="button" className="primary" disabled={busy} onClick={() => act('PUT', '/api/admin/backup', { enabled: true }, '자동 백업을 켰어요.')}>
              자동 백업 켜기
            </button>
          )}
          <button type="button" className="secondary" disabled={busy || status.running} onClick={() => act('POST', '/api/admin/backup/run')}>
            {status.running ? '백업하는 중이에요…' : '지금 백업하기'}
          </button>
          <button
            type="button"
            className="secondary"
            disabled={busy}
            onClick={() => {
              if (window.confirm('구글 드라이브 연결을 끊을까요? 자동 백업도 꺼져요. 이미 저장된 백업 파일은 드라이브에 남아요.')) {
                act('DELETE', '/api/admin/backup/google', undefined, '연결을 끊었어요.')
              }
            }}
          >
            연결 끊기
          </button>
        </>
      ) : (
        <>
          <p className="backup-line">
            <strong>구글 드라이브</strong> 연결 안 됨 · 자동 백업 꺼짐
          </p>
          <button type="button" className="primary" disabled={busy || !here} onClick={connect}>
            구글 드라이브 연결
          </button>
          {!here && (
            <p className="hint">
              구글 연결은 앱이 있는 컴퓨터에서 <strong>{status.connectAt}</strong> 으로 열어서 해 주세요.
            </p>
          )}
        </>
      )}

      {status.lastSuccessAt && (
        <p className="backup-line">
          <strong>마지막 백업</strong> {when(status.lastSuccessAt)}
        </p>
      )}
      {status.lastError && (
        <p className="error" role="alert">
          {status.lastError}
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
