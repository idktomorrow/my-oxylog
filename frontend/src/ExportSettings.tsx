import { useState } from 'react'

/** 기록 내보내기 in 설정: saves every reading on this phone as a file that opens in a sheet app. */
export function ExportSettings() {
  const [busy, setBusy] = useState(false)
  const [message, setMessage] = useState<{ text: string; error: boolean } | null>(null)

  async function download() {
    setBusy(true)
    setMessage(null)
    try {
      const res = await fetch('/api/readings/export')
      if (!res.ok) throw new Error(`export ${res.status}`)
      const url = URL.createObjectURL(await res.blob())
      const a = document.createElement('a')
      a.href = url
      a.download = `산소일기-기록-${todayText()}.csv`
      document.body.appendChild(a)
      a.click()
      a.remove()
      setTimeout(() => URL.revokeObjectURL(url), 60_000)
      setMessage({ text: '기록 파일을 받았어요. 휴대폰의 "내 파일" → "다운로드"에 있어요.', error: false })
    } catch {
      setMessage({ text: '파일을 받지 못했어요. 인터넷 연결을 확인한 뒤 다시 해 주세요.', error: true })
    } finally {
      setBusy(false)
    }
  }

  return (
    <section className="settings-card" aria-labelledby="export-title">
      <h2 id="export-title">기록 내보내기</h2>
      <p className="hint">지금까지의 기록을 파일 하나로 휴대폰에 저장해요. 엑셀에서 열 수 있어요.</p>
      <button type="button" className="primary" onClick={download} disabled={busy}>
        {busy ? '받는 중이에요…' : '기록 파일 받기'}
      </button>
      {message && (
        <p className={message.error ? 'error' : 'saved-notice'} role={message.error ? 'alert' : 'status'}>
          {message.text}
        </p>
      )}
    </section>
  )
}

function todayText() {
  const d = new Date()
  const pad = (n: number) => String(n).padStart(2, '0')
  return `${d.getFullYear()}-${pad(d.getMonth() + 1)}-${pad(d.getDate())}`
}
