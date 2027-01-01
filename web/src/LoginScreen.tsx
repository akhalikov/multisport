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
      <div className="login-card">
        <div className="login-brand">
          <img src="/logo.svg" alt="" width="40" height="40" />
          <h1>Multisport</h1>
        </div>
        <p className="muted">
          A multisport engine for one athlete working through a goal stack: a long gravel time attempt, a sprint
          triathlon, and an IRONMAN 70.3.
        </p>
        {failureMessage && <p role="alert">{failureMessage}</p>}
        <a className="strava-login" href="/api/login/strava">
          <img src="/btn_strava_connect_with_orange.svg" alt="Connect with Strava" width="237" height="48" />
        </a>
        <p className="muted small">
          <a href="/privacy.html">Privacy</a>
        </p>
      </div>
    </main>
  )
}
