import { StrictMode } from 'react'
import { createRoot } from 'react-dom/client'
import App from './App'
import { consumeEmailCallback } from './auth/callback'
import './index.css'

const callbackResult = consumeEmailCallback()

createRoot(document.getElementById('root')!).render(
  <StrictMode>
    <App callbackResult={callbackResult} />
  </StrictMode>,
)
