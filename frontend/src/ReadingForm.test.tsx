import { render, screen } from '@testing-library/react'
import userEvent from '@testing-library/user-event'
import { describe, expect, it, vi } from 'vitest'
import { ReadingForm } from './ReadingForm'
import { fakeServer } from './test/fakeServer'

describe('ReadingForm (직접 입력)', () => {
  it('saves the numbers typed in', async () => {
    const calls = fakeServer({ 'POST /api/readings': { status: 201, json: { id: 1 } } })
    const onSaved = vi.fn()
    render(<ReadingForm onSaved={onSaved} onCancel={vi.fn()} />)

    await userEvent.type(screen.getByLabelText('산소포화도'), '95')
    await userEvent.type(screen.getByLabelText('맥박'), '72')
    await userEvent.click(screen.getByRole('button', { name: '저장' }))

    await vi.waitFor(() => expect(onSaved).toHaveBeenCalled())
    expect(calls[0].body).toMatchObject({ spo2: 95, pulse: 72, pi: null, memo: null })
  })

  it('the step buttons change the number by one', async () => {
    render(<ReadingForm onSaved={vi.fn()} onCancel={vi.fn()} />)
    const spo2 = screen.getByLabelText('산소포화도')

    await userEvent.type(spo2, '95')
    await userEvent.click(screen.getByRole('button', { name: '산소포화도 1 올리기' }))

    expect(spo2).toHaveValue('96')
  })

  it('refuses a number with a decimal point without calling the server', async () => {
    const calls = fakeServer({})
    render(<ReadingForm onSaved={vi.fn()} onCancel={vi.fn()} />)

    await userEvent.type(screen.getByLabelText('산소포화도'), '95.5')
    await userEvent.type(screen.getByLabelText('맥박'), '72')
    await userEvent.click(screen.getByRole('button', { name: '저장' }))

    expect(screen.getByRole('alert')).toHaveTextContent('산소포화도는 점 없이 숫자만 넣어 주세요.')
    expect(calls).toHaveLength(0)
  })

  it("shows the server's plain-words message when it refuses", async () => {
    fakeServer({ 'POST /api/readings': { status: 400, json: { message: '산소포화도는 0에서 100 사이로 넣어 주세요.' } } })
    render(<ReadingForm onSaved={vi.fn()} onCancel={vi.fn()} />)

    await userEvent.type(screen.getByLabelText('산소포화도'), '120')
    await userEvent.type(screen.getByLabelText('맥박'), '72')
    await userEvent.click(screen.getByRole('button', { name: '저장' }))

    expect(await screen.findByRole('alert')).toHaveTextContent('산소포화도는 0에서 100 사이로 넣어 주세요.')
  })
})
