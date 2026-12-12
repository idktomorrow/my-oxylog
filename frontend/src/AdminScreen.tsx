import { useEffect, useState, type FormEvent } from 'react'
import { ACTIVITY_LABELS, BREATHLESSNESS_LABELS, type Reading } from './api'
import {
  createAccount,
  fetchManagedAccounts,
  fetchManagedReadings,
  resetPassword,
  type ManagedAccount,
} from './adminApi'

/** Today in Korean time as YYYY-MM-DD. */
function koreanToday(): string {
  return new Date().toLocaleDateString('sv-SE', { timeZone: 'Asia/Seoul' })
}

/** Admin screen (ADR-0004): make accounts, reset passwords, look at (not change) readings. */
export function AdminScreen({ onClose }: { onClose: () => void }) {
  const [accounts, setAccounts] = useState<ManagedAccount[] | null>(null)
  const [loadError, setLoadError] = useState(false)
  const [viewing, setViewing] = useState<ManagedAccount | null>(null)

  async function load() {
    try {
      setAccounts(await fetchManagedAccounts())
      setLoadError(false)
    } catch {
      setLoadError(true)
    }
  }

  useEffect(() => {
    load()
  }, [])

  if (viewing) {
    return <ManagedReadings account={viewing} onBack={() => setViewing(null)} />
  }

  return (
    <main className="screen">
      <h1>관리자</h1>
      <button type="button" className="secondary" onClick={onClose}>
        내 기록 화면으로
      </button>

      <NewAccountForm onCreated={load} />

      <section>
        <h2>내가 만든 계정</h2>
        {loadError && <p className="error">계정 목록을 불러오지 못했어요.</p>}
        {accounts !== null && accounts.length === 0 && <p className="hint">아직 만든 계정이 없어요.</p>}
        <ul className="reading-list">
          {accounts?.map((a) => (
            <AccountRow key={a.id} account={a} onView={() => setViewing(a)} />
          ))}
        </ul>
      </section>
    </main>
  )
}

function NewAccountForm({ onCreated }: { onCreated: () => void }) {
  const [username, setUsername] = useState('')
  const [password, setPassword] = useState('')
  const [message, setMessage] = useState<{ ok: boolean; text: string } | null>(null)
  const [busy, setBusy] = useState(false)

  async function submit(e: FormEvent) {
    e.preventDefault()
    setBusy(true)
    const result = await createAccount(username, password)
    setBusy(false)
    if (result.ok) {
      setMessage({ ok: true, text: `'${username.trim()}' 계정을 만들었어요.` })
      setUsername('')
      setPassword('')
      onCreated()
    } else {
      setMessage({ ok: false, text: result.message })
    }
  }

  return (
    <section>
      <h2>새 계정 만들기</h2>
      <form onSubmit={submit} noValidate>
        <label htmlFor="new-username">아이디</label>
        <input id="new-username" autoComplete="off" value={username} onChange={(e) => setUsername(e.target.value)} />
        <label htmlFor="new-password">비밀번호 (8글자 이상)</label>
        <input id="new-password" type="text" autoComplete="new-password" value={password} onChange={(e) => setPassword(e.target.value)} />
        {message && <p className={message.ok ? 'hint' : 'error'} role="status">{message.text}</p>}
        <button type="submit" className="primary" disabled={busy}>
          계정 만들기
        </button>
      </form>
    </section>
  )
}

function AccountRow({ account, onView }: { account: ManagedAccount; onView: () => void }) {
  const [resetting, setResetting] = useState(false)
  const [password, setPassword] = useState('')
  const [message, setMessage] = useState<{ ok: boolean; text: string } | null>(null)

  async function submit(e: FormEvent) {
    e.preventDefault()
    const result = await resetPassword(account.id, password)
    if (result.ok) {
      setMessage({ ok: true, text: '비밀번호를 바꿨어요. 다른 기기에서는 다시 로그인해야 해요.' })
      setPassword('')
      setResetting(false)
    } else {
      setMessage({ ok: false, text: result.message })
    }
  }

  return (
    <li className="reading-row">
      <strong>{account.username}</strong>
      <button type="button" className="secondary" onClick={onView}>
        기록 보기
      </button>
      {!resetting && (
        <button type="button" className="secondary" onClick={() => setResetting(true)}>
          비밀번호 새로 정하기
        </button>
      )}
      {resetting && (
        <form onSubmit={submit} noValidate>
          <label htmlFor={`reset-${account.id}`}>새 비밀번호 (8글자 이상)</label>
          <input id={`reset-${account.id}`} type="text" autoComplete="new-password" value={password} onChange={(e) => setPassword(e.target.value)} />
          <button type="submit" className="primary">
            바꾸기
          </button>
          <button type="button" className="secondary" onClick={() => setResetting(false)}>
            취소
          </button>
        </form>
      )}
      {message && <p className={message.ok ? 'hint' : 'error'} role="status">{message.text}</p>}
    </li>
  )
}

/** Read-only list of one day's readings of a managed account. */
function ManagedReadings({ account, onBack }: { account: ManagedAccount; onBack: () => void }) {
  const [date, setDate] = useState(koreanToday)
  const [readings, setReadings] = useState<Reading[] | null>(null)
  const [loadError, setLoadError] = useState(false)

  useEffect(() => {
    let cancelled = false
    fetchManagedReadings(account.id, date)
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
  }, [account.id, date])

  return (
    <main className="screen">
      <h1>{account.username}님의 기록</h1>
      <button type="button" className="secondary" onClick={onBack}>
        관리자 화면으로
      </button>
      <label htmlFor="managed-date">날짜</label>
      <input id="managed-date" type="date" value={date} max={koreanToday()} onChange={(e) => e.target.value && setDate(e.target.value)} />
      {loadError && <p className="error">기록을 불러오지 못했어요.</p>}
      {readings !== null && readings.length === 0 && <p className="hint">이 날은 기록이 없어요.</p>}
      <ul className="reading-list">
        {readings?.map((r) => (
          <li key={r.id} className="reading-row">
            <div className="reading-time">
              {new Date(r.measuredAt).toLocaleTimeString('ko-KR', { hour: 'numeric', minute: '2-digit', timeZone: 'Asia/Seoul' })}
            </div>
            <div className="reading-vitals">
              <span>산소 <strong>{r.spo2}</strong>%</span>
              <span>맥박 <strong>{r.pulse}</strong></span>
              {r.pi !== null && <span>PI <strong>{r.pi}</strong></span>}
            </div>
            <div className="reading-extras">
              {[
                r.activity && ACTIVITY_LABELS[r.activity],
                r.breathlessness && BREATHLESSNESS_LABELS[r.breathlessness],
                r.oxygenInUse === true ? '산소 켬' : r.oxygenInUse === false ? '산소 끔' : null,
              ]
                .filter(Boolean)
                .join(' · ')}
            </div>
          </li>
        ))}
      </ul>
    </main>
  )
}
