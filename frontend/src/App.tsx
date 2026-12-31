import { useEffect, useState } from 'react'
import { fetchMe, logout, type Me } from './api'
import { LoginScreen } from './LoginScreen'
import { HomeScreen } from './HomeScreen'
import { AdminScreen } from './AdminScreen'

type State = { status: 'loading' } | { status: 'loggedOut' } | { status: 'loggedIn'; me: Me }

async function whoAmI(): Promise<State> {
  try {
    const me = await fetchMe()
    return me ? { status: 'loggedIn', me } : { status: 'loggedOut' }
  } catch {
    return { status: 'loggedOut' }
  }
}

export default function App() {
  const [state, setState] = useState<State>({ status: 'loading' })
  // Back from Google's sign-in (자동 백업) → straight to the admin screen.
  const [adminOpen, setAdminOpen] = useState(() => new URLSearchParams(window.location.search).has('backup'))

  async function refresh() {
    setState(await whoAmI())
  }

  useEffect(() => {
    whoAmI().then(setState)
  }, [])

  if (state.status === 'loading') {
    return <main className="screen center"><p className="hint">불러오는 중이에요…</p></main>
  }
  if (state.status === 'loggedOut') {
    return <LoginScreen onLoggedIn={refresh} />
  }
  const isAdmin = state.me.role === 'ADMIN'
  if (isAdmin && adminOpen) {
    return <AdminScreen onClose={() => setAdminOpen(false)} />
  }
  return (
    <>
      {state.me.demo && (
        <div className="demo-banner" role="note">
          <strong>체험 계정이에요</strong>
          <span>기록과 사진은 모두 가짜예요. 매일 밤 처음 상태로 돌아가요.</span>
        </div>
      )}
      {isAdmin && (
        <div className="admin-bar">
          <button type="button" className="secondary" onClick={() => setAdminOpen(true)}>
            관리자 화면
          </button>
        </div>
      )}
      <HomeScreen
        onLogout={async () => {
          await logout()
          setAdminOpen(false)
          setState({ status: 'loggedOut' })
        }}
      />
    </>
  )
}
