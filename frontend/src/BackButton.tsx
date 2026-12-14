import { useEffect } from 'react'
import { useBackHandler } from './backNavigation'

/** The same "‹ 뒤로" at the top left of every screen; the phone's back button does the same. */
export function BackButton({ onBack, disabled = false }: { onBack: () => void; disabled?: boolean }) {
  useBackHandler(() => {
    if (!disabled) onBack()
  })
  // A new screen starts at its top, where this button is, not where the last screen was scrolled to.
  useEffect(() => {
    window.scrollTo(0, 0)
  }, [])
  return (
    <button type="button" className="back-button" onClick={onBack} disabled={disabled}>
      ‹ 뒤로
    </button>
  )
}
