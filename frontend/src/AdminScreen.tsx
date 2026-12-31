import { BackButton } from './BackButton'
import { BackupSettings } from './BackupSettings'
import { GuardianAlertSettings } from './GuardianAlertSettings'
import { useEffect, useMemo, useState, type FormEvent } from 'react'
import { createAccount, fetchManagedAccounts, resetPassword, type ManagedAccount } from './adminApi'
import { CalendarScreen } from './CalendarScreen'
import { managedCalendar } from './calendarApi'
import { SummaryScreen } from './SummaryScreen'
import { managedSummary } from './summaryApi'

/** Admin screen (ADR-0004): make accounts, reset passwords, look at (not change) readings. */
export function AdminScreen({ onClose }: { onClose: () => void }) {
  const [accounts, setAccounts] = useState<ManagedAccount[] | null>(null)
  const [loadError, setLoadError] = useState(false)
  const [viewing, setViewing] = useState<ManagedAccount | null>(null)
  const [summaryOf, setSummaryOf] = useState<ManagedAccount | null>(null)

  function show(list: Promise<ManagedAccount[]>) {
    list.then(
      (a) => {
        setAccounts(a)
        setLoadError(false)
      },
      () => setLoadError(true),
    )
  }

  function load() {
    show(fetchManagedAccounts())
  }

  useEffect(() => {
    show(fetchManagedAccounts())
  }, [])

  if (summaryOf) {
    return <ManagedSummary account={summaryOf} onBack={() => setSummaryOf(null)} />
  }
  if (viewing) {
    return <ManagedCalendar account={viewing} onBack={() => setViewing(null)} />
  }

  return (
    <main className="screen">
      <BackButton onBack={onClose} />
      <h1>관리자</h1>

      <NewAccountForm onCreated={load} />

      <section>
        <h2>내가 만든 계정</h2>
        {loadError && <p className="error">계정 목록을 불러오지 못했어요.</p>}
        {accounts !== null && accounts.length === 0 && <p className="hint">아직 만든 계정이 없어요.</p>}
        <ul className="reading-list">
          {accounts?.map((a) => (
            <AccountRow key={a.id} account={a} onView={() => setViewing(a)} onSummary={() => setSummaryOf(a)} />
          ))}
        </ul>
      </section>

      <GuardianAlertSettings />

      <BackupSettings />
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

function AccountRow({ account, onView, onSummary }: { account: ManagedAccount; onView: () => void; onSummary: () => void }) {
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
      <button type="button" className="secondary" onClick={onSummary}>
        진료용 요약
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

/** Read-only calendar of an account this admin made: same screens as the owner's, without changes. */
function ManagedCalendar({ account, onBack }: { account: ManagedAccount; onBack: () => void }) {
  const source = useMemo(() => managedCalendar(account.id), [account.id])
  return (
    <CalendarScreen
      title={`${account.username}님의 기록`}
      source={source}
      readOnly
      onBack={onBack}
    />
  )
}

/** 진료용 요약 of an account this admin made, to print or save as a PDF before a visit. */
function ManagedSummary({ account, onBack }: { account: ManagedAccount; onBack: () => void }) {
  const source = useMemo(() => managedSummary(account.id), [account.id])
  return <SummaryScreen source={source} onBack={onBack} />
}
