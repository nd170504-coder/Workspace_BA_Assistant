export interface CallbackResult {
  status: 'confirmed' | 'expired' | 'failed' | 'unknown'
}

export function consumeEmailCallback(): CallbackResult {
  if (window.location.pathname !== '/auth/callback') return { status: 'unknown' }

  const fragment = new URLSearchParams(window.location.hash.slice(1))
  const query = new URLSearchParams(window.location.search)
  const error = fragment.get('error') || query.get('error')
  const code = fragment.get('error_code') || query.get('error_code')
  const hasSession = Boolean(fragment.get('access_token'))

  // Remove confirmation credentials before rendering, requests or router navigation.
  // Never copy these tokens into app state, logs, storage or the backend.
  window.history.replaceState(window.history.state, '', window.location.pathname)

  if (code === 'otp_expired') return { status: 'expired' }
  if (error || code) return { status: 'failed' }
  return { status: hasSession ? 'confirmed' : 'unknown' }
}
