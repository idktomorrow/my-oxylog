import { render, screen } from '@testing-library/react'
import userEvent from '@testing-library/user-event'
import { describe, expect, it, vi } from 'vitest'
import { LoginScreen } from './LoginScreen'
import { fakeServer } from './test/fakeServer'

describe('LoginScreen', () => {
  it('asks for both fields before calling the server', async () => {
    const calls = fakeServer({ 'GET /api/demo': { json: { enabled: false } } })
    render(<LoginScreen onLoggedIn={vi.fn()} />)

    await userEvent.click(screen.getByRole('button', { name: '들어가기' }))

    expect(screen.getByRole('alert')).toHaveTextContent('아이디와 비밀번호를 모두 넣어 주세요.')
    expect(calls.some((c) => c.url === '/api/login')).toBe(false)
  })

  it("shows the server's message when the password is wrong", async () => {
    fakeServer({
      'GET /api/demo': { json: { enabled: false } },
      'POST /api/login': { status: 401, json: { message: '아이디나 비밀번호가 맞지 않아요.' } },
    })
    const onLoggedIn = vi.fn()
    render(<LoginScreen onLoggedIn={onLoggedIn} />)

    await userEvent.type(screen.getByLabelText('아이디'), 'synthetic-user')
    await userEvent.type(screen.getByLabelText('비밀번호'), 'wrong-password')
    await userEvent.click(screen.getByRole('button', { name: '들어가기' }))

    expect(await screen.findByRole('alert')).toHaveTextContent('아이디나 비밀번호가 맞지 않아요.')
    expect(onLoggedIn).not.toHaveBeenCalled()
  })

  it('logs in with the trimmed username', async () => {
    const calls = fakeServer({
      'GET /api/demo': { json: { enabled: false } },
      'POST /api/login': { status: 204 },
    })
    const onLoggedIn = vi.fn()
    render(<LoginScreen onLoggedIn={onLoggedIn} />)

    await userEvent.type(screen.getByLabelText('아이디'), '  synthetic-user ')
    await userEvent.type(screen.getByLabelText('비밀번호'), 'synthetic-password')
    await userEvent.click(screen.getByRole('button', { name: '들어가기' }))

    await vi.waitFor(() => expect(onLoggedIn).toHaveBeenCalled())
    expect(calls.find((c) => c.url === '/api/login')?.body).toEqual({
      username: 'synthetic-user',
      password: 'synthetic-password',
    })
  })

  it('offers the demo account only when the server has it on', async () => {
    fakeServer({ 'GET /api/demo': { json: { enabled: true } } })
    render(<LoginScreen onLoggedIn={vi.fn()} />)

    expect(await screen.findByRole('button', { name: /체험/ })).toBeInTheDocument()
  })
})
