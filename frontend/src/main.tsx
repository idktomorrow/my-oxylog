import { StrictMode } from 'react'
import { createRoot } from 'react-dom/client'
import './index.css'
import App from './App.tsx'
import { OfflineBanner } from './OfflineBanner'
import { registerServiceWorker } from './registerServiceWorker'
import { applyTextSize, savedTextSize } from './textSize'

applyTextSize(savedTextSize())

createRoot(document.getElementById('root')!).render(
  <StrictMode>
    <OfflineBanner />
    <App />
  </StrictMode>,
)

registerServiceWorker()
