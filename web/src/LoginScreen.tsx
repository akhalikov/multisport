import { useEffect, useState } from 'react'

const FAILURE_MESSAGES = new Map([
  ['denied', 'You did not approve the Strava login.'],
  ['expired', 'The Strava login took too long. Try again.'],
  ['not-allowed', 'This Strava account has no access.'],
  ['failed', 'Strava did not answer as expected. Try again later.'],
])

export function LoginScreen() {
  const [failureReason] = useState(() => new URLSearchParams(window.location.search).get('login'))
  const failureMessage = FAILURE_MESSAGES.get(failureReason ?? '')

  // A reload must not show an old failure again.
  useEffect(() => window.history.replaceState(null, '', window.location.pathname), [])

  return (
    <main className="login">
      <img src="/icon.svg" alt="" width="56" height="56" />
      <h1>Multisport</h1>
      {failureMessage && <p role="alert">{failureMessage}</p>}
      <a className="strava-login" href="/api/login/strava">
        <img src="/btn_strava_connect_with_orange.svg" alt="Connect with Strava" width="237" height="48" />
      </a>
      <p className="muted">
        <a href="/privacy.html">Privacy</a>
      </p>
    </main>
  )
}
