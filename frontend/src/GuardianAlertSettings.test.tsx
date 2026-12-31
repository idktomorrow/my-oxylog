import { render, screen } from '@testing-library/react'
import userEvent from '@testing-library/user-event'
import { describe, expect, it } from 'vitest'
import { GuardianAlertSettings } from './GuardianAlertSettings'
import { fakeServer } from './test/fakeServer'

const URL = '/api/admin/guardian-alert'

describe('GuardianAlertSettings (보호자 알림)', () => {
  it('is not turned on when no device could receive it', async () => {
    // jsdom, like a plain browser tab, cannot get push notifications.
    const calls = fakeServer({ [`GET ${URL}`]: { json: { enabled: false, devices: 0, publicKey: 'k' } } })
    render(<GuardianAlertSettings />)

    await userEvent.click(await screen.findByRole('button', { name: '보호자 알림 켜기' }))

    expect(screen.getByRole('alert')).toHaveTextContent('이 화면에서는 알림을 받을 수 없어요.')
    expect(calls.some((c) => c.method === 'PUT')).toBe(false)
  })

  it("turns on with another phone of the admin's already receiving", async () => {
    const calls = fakeServer({
      [`GET ${URL}`]: { json: { enabled: false, devices: 1, publicKey: 'k' } },
      [`PUT ${URL}`]: (call) => ({ json: { enabled: (call.body as { enabled: boolean }).enabled, devices: 1, publicKey: 'k' } }),
    })
    render(<GuardianAlertSettings />)

    await userEvent.click(await screen.findByRole('button', { name: '보호자 알림 켜기' }))

    expect(await screen.findByText('✓ 보호자 알림이 켜져 있어요')).toBeInTheDocument()
    expect(screen.getByText(/알림 받는 기기/)).toHaveTextContent('알림 받는 기기: 1대')
    expect(calls.find((c) => c.method === 'PUT')?.body).toEqual({ enabled: true })
  })

  it('turning it off tells the server', async () => {
    const calls = fakeServer({
      [`GET ${URL}`]: { json: { enabled: true, devices: 1, publicKey: 'k' } },
      [`PUT ${URL}`]: { json: { enabled: false, devices: 1, publicKey: 'k' } },
    })
    render(<GuardianAlertSettings />)

    await userEvent.click(await screen.findByRole('button', { name: '알림 끄기' }))

    expect(await screen.findByText('보호자 알림을 껐어요. 이제 알림이 가지 않아요.')).toBeInTheDocument()
    expect(calls.find((c) => c.method === 'PUT')?.body).toEqual({ enabled: false })
  })
})
