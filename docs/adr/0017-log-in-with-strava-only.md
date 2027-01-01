# 0017 — Log in with Strava only, and sign sessions with their own secret

- **Status**: Proposed
- **Date**: 2027-01-01
- **Supersedes**: the password part of
  [ADR 0010](0010-protect-the-api-with-one-password-and-a-session-cookie.md). The session cookie and the
  rule that everything under `/api` is closed stay.

## Context

Artur wants a **Connect with Strava** button, and no password login next to it. One person uses the app.

Strava uses OAuth: Strava asks the user, then sends our server a one-time code. The server swaps the code
for a token, and that answer names the athlete. Four of Strava's rules shape the design (read on
Jan 1, 2027):

- Creating an API app [needs a paid subscription](https://developers.strava.com/docs/getting-started/). A
  new app lets only its owner connect.
- The [API Policy](https://www.strava.com/legal/api_policy) bans the use of Strava data in any AI
  application (5.3). The Claude coach will read Multisport's data.
- The policy asks for a privacy page (7.3), a contact and a link to the user's Strava account (2.4).
- The [button](https://developers.strava.com/guidelines/) must be Strava's own file, 48 px high, not
  changed. "Strava" must not be in the app's name.

## Decision

**Strava is the only login. The backend runs the OAuth flow itself, accepts one athlete ID, and then sets
the 30-day session cookie of ADR 0010.**

| Request | Answer |
|---|---|
| `GET /api/login/strava` | 303 to Strava, and a state cookie |
| `GET /api/login/strava/callback`, right athlete | 303 to `/`, and the session cookie |
| The same, when something is wrong | 303 to `/?login=<reason>`, and no session cookie |
| `POST /api/login` | Gone. 401 without a session, like every other path under `/api` |

The callback checks in this order:

1. `state` in the address equals the state cookie. If not: `expired`.
2. Strava sent no `error`. `access_denied` gives `denied`. Any other error, or no code: `failed`.
3. Strava names an athlete for the code within 10 seconds. If not: `failed`.
4. The athlete is `STRAVA_ATHLETE_ID`. If not: `not-allowed`.

- **Login only.** The scope is `read`, the smallest one that fits. The server reads the athlete ID and
  drops the rest of the answer. It stores no token. Training data still comes from Garmin. **No Strava data
  may enter the database or the coach's input.**
- **State cookie** `multisport_strava_state`: 32 random bytes, 10 minutes, `Path=/api/login/strava`,
  `HttpOnly`, `Secure`, `SameSite=Lax`. It proves that the login started in this browser. It cannot be
  `Strict`, because the browser comes back from strava.com.
- **Session cookie:** the name, the format, the 30 days and `SameSite=Strict` stay. The signing key is now
  `SESSION_SECRET`.
- **Settings**, all required, so the app does not start without them: `STRAVA_CLIENT_ID`,
  `STRAVA_CLIENT_SECRET`, `STRAVA_ATHLETE_ID`, `SESSION_SECRET` and `APP_URL`. `APP_PASSWORD` is not read
  any more. The athlete ID is personal data, so it lives only in the settings.
- **Login screen:** the Multisport logo (three blocks in the swim, bike and run colours), Strava's button, one line that says why a login failed, and a link to the privacy page.
  The privacy page links to the Strava account. The line comes from a fixed list, never from the address.

## Alternatives considered

- **Keep the password as a backup.** It works when Strava does not. Artur decided against it: two ways in,
  and a password that anyone can try to guess.
- **The Quarkus OIDC extension.** It has a Strava provider. But it brings its own session, which would
  replace the cookie, the filter and the tests that work today. By default it also asks for
  `activity:read`, which a login does not need.
- **Take the app's address from the request** instead of `APP_URL`. Railway's proxy and the Vite dev server
  both change the host that the server sees.

## Consequences

- **No Strava, no new login.** This happens when Strava is down, when it closes the API app, or perhaps when
  the subscription ends (Strava's pages do not say). An open session works until its 30 days end, because
  the backend asks Strava only at login.
- **The Strava account is the key to the dashboard.** It needs a strong password of its own.
- **Nobody can guess a password any more.** The signing key is random and is never typed.
- **To end every session**, change `SESSION_SECRET` and deploy. The deploy of this change ends the sessions
  that are open now.
- **Open point:** the policy also bans using the API "in connection with" the operation of an AI
  application. The coach runs outside the app and never sees Strava data, so this ADR reads the rule as met.
  Strava decides in its sole discretion. If it disagrees, the app needs another login and a new ADR.
- **The local dashboard needs the real Strava values** in `backend/.env`. For other work, invented values
  are enough.

## Implementation notes

Before the first deploy, by hand, once:

1. Create the app at [strava.com/settings/api](https://www.strava.com/settings/api): name `Multisport`,
   callback domain `multisport-production.up.railway.app`. Strava always allows `localhost`, so the same app
   works on the Mac.
2. Railway, app service, Variables: the five settings above. `SESSION_SECRET` comes from
   `openssl rand -hex 32`. `APP_URL` is `https://multisport-production.up.railway.app`, without a slash at
   the end.
3. Leave `APP_PASSWORD` in place until the first Strava login works. Then a revert of this change brings the
   password login back. Delete the variable after that.

In the code: `LoginResource` and `LoginStateCookie` (`infrastructure/inbound/`), `CreateSessionAction`
(`application/`), `StravaClient` (`infrastructure/outbound/`), `LoginScreen.tsx` and `public/privacy.html`
(`web/`). `SessionFilter` lists the two open paths.

## Verification

- The backend and web test suites pass. Five deliberate breaks each made a test fail: no athlete check, no
  state check, no check for a missing state, a `Strict` state cookie, and a filter that opens every path
  below the login.
- The packaged app and the web app ran together in Chromium, against a fake Strava on another site. The right
  athlete reached the dashboard. A refusal, a forged state and another athlete did not.
- The packaged app called the real Strava with an invented client. Strava answered 401, and the screen got
  `failed`.
- The app stops at start when `SESSION_SECRET` is missing.
- **Not done:** a login with a real Strava app, and a login in Safari. Do both on production after the first
  deploy.

Screenshots: [light](../superpowers/screenshots/2027-01-01-login-light.png),
[dark](../superpowers/screenshots/2027-01-01-login-dark.png).
