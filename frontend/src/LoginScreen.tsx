import { useEffect, useState, type FormEvent } from 'react'
import { demoLogin, fetchDemoEnabled, login } from './api'

export function LoginScreen({ onLoggedIn }: { onLoggedIn: () => void }) {
  const [username, setUsername] = useState('')
  const [password, setPassword] = useState('')
  const [error, setError] = useState<string | null>(null)
  const [busy, setBusy] = useState(false)
  const [demoEnabled, setDemoEnabled] = useState(false)

  useEffect(() => {
    fetchDemoEnabled().then(setDemoEnabled)
  }, [])

  async function tryDemo() {
    setBusy(true)
    setError(null)
    const result = await demoLogin()
    setBusy(false)
    if (result.ok) onLoggedIn()
    else setError(result.message)
  }

  async function submit(e: FormEvent) {
    e.preventDefault()
    if (!username.trim() || !password) {
      setError('아이디와 비밀번호를 모두 넣어 주세요.')
      return
    }
    setBusy(true)
    setError(null)
    const result = await login(username.trim(), password)
    setBusy(false)
    if (result.ok) onLoggedIn()
    else setError(result.message)
  }

  return (
    <main className="screen">
      <h1>산소 기록</h1>
      <form onSubmit={submit} noValidate>
        <label htmlFor="username">아이디</label>
        <input
          id="username"
          autoComplete="username"
          autoCapitalize="none"
          value={username}
          onChange={(e) => setUsername(e.target.value)}
        />
        <label htmlFor="password">비밀번호</label>
        <input
          id="password"
          type="password"
          autoComplete="current-password"
          value={password}
          onChange={(e) => setPassword(e.target.value)}
        />
        {error && <p className="error" role="alert">{error}</p>}
        <button type="submit" className="primary" disabled={busy}>
          {busy ? '들어가는 중이에요…' : '들어가기'}
        </button>
      </form>
      {demoEnabled && (
        <section className="demo-entry">
          <p className="hint">계정이 없어도 가짜 기록으로 둘러볼 수 있어요.</p>
          <button type="button" className="secondary big" disabled={busy} onClick={tryDemo}>
            체험해 보기
          </button>
        </section>
      )}
    </main>
  )
}
