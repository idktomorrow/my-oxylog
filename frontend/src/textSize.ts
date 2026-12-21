/** How big the whole app's text is: one root font size, which every rem in the CSS follows. */
export type TextSize = 'normal' | 'large' | 'xlarge'

export const TEXT_SIZES: { value: TextSize; label: string; px: number }[] = [
  { value: 'normal', label: '보통', px: 22 },
  { value: 'large', label: '크게', px: 25 },
  { value: 'xlarge', label: '아주 크게', px: 28 },
]

const KEY = 'oxylog.textSize'

export function savedTextSize(): TextSize {
  try {
    const saved = localStorage.getItem(KEY)
    if (TEXT_SIZES.some((s) => s.value === saved)) return saved as TextSize
  } catch {
    // storage blocked: fall back to the default
  }
  return 'normal'
}

export function applyTextSize(size: TextSize) {
  const px = TEXT_SIZES.find((s) => s.value === size)?.px ?? 22
  document.documentElement.style.fontSize = `${px}px`
}

export function saveTextSize(size: TextSize) {
  try {
    localStorage.setItem(KEY, size)
  } catch {
    // storage blocked: the size still applies until the app is closed
  }
  applyTextSize(size)
}
