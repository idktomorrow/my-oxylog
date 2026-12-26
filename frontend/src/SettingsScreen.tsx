import { useState } from 'react'
import { BackButton } from './BackButton'
import { ExportSettings } from './ExportSettings'
import { ReminderSettings } from './ReminderSettings'
import { TEXT_SIZES, saveTextSize, savedTextSize, type TextSize } from './textSize'

export function SettingsScreen({ onClose, onLogout }: { onClose: () => void; onLogout: () => void }) {
  const [textSize, setTextSize] = useState<TextSize>(savedTextSize)

  function choose(size: TextSize) {
    setTextSize(size)
    saveTextSize(size)
  }

  return (
    <main className="screen">
      <BackButton onBack={onClose} />
      <h1>설정</h1>

      <section className="settings-card" aria-labelledby="text-size-title">
        <h2 id="text-size-title">글씨 크기</h2>
        <p className="hint">누르면 바로 바뀌어요.</p>
        <div className="size-options">
          {TEXT_SIZES.map((s) => (
            <button
              key={s.value}
              type="button"
              className={`size-option${textSize === s.value ? ' selected' : ''}`}
              aria-pressed={textSize === s.value}
              onClick={() => choose(s.value)}
            >
              {/* each choice is written in its own size, so it previews itself */}
              <span style={{ fontSize: `${s.px * 1.1}px` }}>{s.label}</span>
            </button>
          ))}
        </div>
      </section>

      <ReminderSettings />

      <ExportSettings />

      <button type="button" className="secondary" onClick={onLogout}>
        로그아웃
      </button>
    </main>
  )
}
