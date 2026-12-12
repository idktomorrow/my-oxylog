import { useEffect, useState } from 'react'
import { fetchMe, logout, type Me } from './api'
import { LoginScreen } from './LoginScreen'
import { HomeScreen } from './HomeScreen'

type State = { status: 'loading' } | { status: 'loggedOut' } | { status: 'loggedIn'; me: Me }

export default function App() {
  const [state, setState] = useState<State>({ status: 'loading' })

  async function refresh() {
    try {
      const me = await fetchMe()
      setState(me ? { status: 'loggedIn', me } : { status: 'loggedOut' })
    } catch {
      setState({ status: 'loggedOut' })
    }
  }

  useEffect(() => {
    refresh()
  }, [])

  if (state.status === 'loading') {
    return <main className="screen center"><p className="hint">불러오는 중이에요…</p></main>
  }
  if (state.status === 'loggedOut') {
    return <LoginScreen onLoggedIn={refresh} />
  }
  return (
    <HomeScreen
      onLogout={async () => {
        await logout()
        setState({ status: 'loggedOut' })
      }}
    />
  )
}
