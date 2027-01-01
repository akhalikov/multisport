# Strava login — design

- **Date**: 2027-01-01
- **Status**: Draft, waits for Artur's approval
- **Builds on**: [ADR 0010](../../adr/0010-protect-the-api-with-one-password-and-a-session-cookie.md)
  (password and session cookie), [ADR 0011](../../adr/0011-web-app.md) (web app),
  [ADR 0012](../../adr/0012-deploy-one-docker-image-to-railway.md) (Railway)

## 1. What Artur wants

Artur asked for a **Connect with Strava** button on the login screen, like the one in Iron Trainer.

**Success:** Artur clicks the button, approves once on Strava, and lands on the dashboard with the same
30-day session that the password gives today. Nobody else can get in with their Strava account.

Artur asked for the button. Everything else below is a proposal for this review.

## 2. Goals, non-goals, anti-goals

**Goals**

- A Strava login that ends in the existing session cookie.
- Only one Strava account is accepted.
- The password login keeps working.

**Non-goals**

- Reading training data from Strava. The data still comes from Garmin.
- Sign in with Apple, a second user, a user table, or a log out button.

**Anti-goals (a failure even if it works)**

- Another Strava user sees the dashboard.
- The athlete ID or a Strava secret is in this public repo, or in a log.
- Artur is locked out because Strava is down or the Strava subscription has ended.

## 3. What Strava requires

Read on Jan 1, 2027, except where noted.

| Fact | What it means here |
|---|---|
| Creating an API app [needs a paid subscription](https://developers.strava.com/docs/getting-started/) | Artur has one |
| A new app starts in "single-player mode": only the owner's account can connect | A second lock. The backend still checks the ID itself |
| The login uses [OAuth](https://developers.strava.com/docs/authentication/) (Strava asks the user, then sends our server a one-time code) | The server swaps the code for a token. The answer includes the athlete |
| The redirect must stay inside the app's callback domain. `localhost` is always allowed | One Strava app serves both production and the Mac |
| The [brand rules](https://developers.strava.com/guidelines/) set the button: 48 px high, orange or white, not modified | Use the official SVG file as it is |
| The app name must not contain "Strava" | Name it `Multisport` |

The [API Agreement](https://www.strava.com/legal/api) (effective June 1, 2026; stored copy from
October 2026) and the [API Policy](https://www.strava.com/legal/api_policy) (effective June 1, 2026) have
no clause about using Strava only as a login. Four rules of the policy matter here:

- **No AI on Strava data** (5.3). Strava data may not reach any AI application. The Claude coach will read
  Multisport's data. So Strava data must never enter the database or the coach's input. This is the
  strongest reason for "login only".
- **A privacy policy** (7.3, 6.5). The app must link to one, and it must say that Strava collects usage data.
  The policy has no exception for an app with one user.
- **Contact and account links** (2.4). The app must show a support contact and a link to the user's Strava
  account.
- **Keep data for at most 7 days** (6.2). Section 5.4 keeps nothing.

One point is open to reading. Section 5.3 also bans the API "in connection with" the operation of an AI
application. Here the coach runs outside the app and never sees Strava data, so this design reads the
rule as met. Strava decides in its sole discretion. If it disagrees, it can close the API app, and the
password still works.

## 4. Approaches

**A. Write the login flow in the backend (proposed).** Two new endpoints and one small HTTP client.
They end in the session cookie from ADR 0010.

- Good: no new dependency. One kind of session. `SessionFilter` still guards everything.
- Cost: we own the security check of the flow (the `state` value, section 5.2).

**B. Use the Quarkus OIDC extension.** It has a ready Strava provider, and it handles the flow for us.

- Good: the library owns the security check.
- Cost: a new dependency with its own session cookie, next to ours. The password login would need a
  bridge between the two. Its Strava provider also asks for `activity:read` by default. A login does
  not need that.

**C. Replace the password with Strava.**

- Good: one way in, and no password to guess.
- Cost: a Strava outage locks Artur out. `APP_PASSWORD` also signs the session cookie, so a new signing
  secret would be needed.

**Pick: A.** The flow is small, and ADR 0010 already has the session.

## 5. Design

### 5.1 The login screen

```
        Multisport

  [ Connect with Strava ]      <- official button

  ----------- or -----------

  Password
  [____________________]
  [ Log in ]

  Privacy · My Strava account
```

**Privacy** opens a short static page, `/privacy.html`. It says what the login reads (the athlete summary
that Strava sends), that nothing from it is stored, how to remove the approval, that Strava collects usage
data, and where to ask questions (the issues page of this repo).

If the Strava login fails, the same screen shows one line above the button:

| Reason in the address | Text |
|---|---|
| `/?login=denied` | You did not approve the Strava login. |
| `/?login=expired` | The Strava login took too long. Try again. |
| `/?login=not-allowed` | This Strava account has no access. |
| `/?login=failed` | Strava did not answer as expected. Try again, or use the password. |

The screen shows only these fixed texts, never text from the address. Then it removes `login` from the
address, so a reload does not show an old error.

### 5.2 The flow

```
Browser                     Multisport                       Strava
  | GET /api/login/strava      |                               |
  |--------------------------->|                               |
  | 302 + state cookie         |                               |
  |<---------------------------|                               |
  | Approve the login                                          |
  |----------------------------------------------------------->|
  | 302 to /api/login/strava/callback?code=...&state=...       |
  |<-----------------------------------------------------------|
  | GET callback               |                               |
  |--------------------------->| check state                   |
  |                            | POST /oauth/token (code)      |
  |                            |------------------------------>|
  |                            | athlete.id                    |
  |                            |<------------------------------|
  | 302 to / + session cookie  | check athlete.id              |
  |<---------------------------|                               |
```

**`GET /api/login/strava`** makes a random `state` value of 32 bytes. It stores the value in a cookie
and sends the browser to Strava with the same value. The `scope` is `read`, the smallest one that fits.

**`GET /api/login/strava/callback`** checks in this order:

1. The `state` in the address equals the one in the cookie. If not: `expired`.
2. Strava sent no `error`. `access_denied` gives `denied`. Any other error gives `failed`.
3. The swap of the code for a token works within 10 seconds. If not: `failed`.
4. `athlete.id` equals `STRAVA_ATHLETE_ID`. If not: `not-allowed`.

Then it sets the session cookie and redirects to `/`. Each outcome deletes the state cookie.

**Why `state`:** it proves that the login started in this browser. Without it, another site could finish
a login that Artur did not start.

### 5.3 Cookies

- **Session cookie:** no change. Same name, signature, 30 days and `SameSite=Strict`.
- **State cookie:** `multisport_strava_state`, 10 minutes, `Path=/api/login/strava`, `HttpOnly`,
  `Secure`, **`SameSite=Lax`**. It cannot be `Strict`: the browser comes back from strava.com, and a
  `Strict` cookie is not sent on that request.

The redirect to `/` does not carry the new `Strict` cookie either. This is fine. `/` is a public static
page, and its own calls to `/api` do carry the cookie. Check this in Chrome and Safari.

### 5.4 Strava tokens

The server reads `athlete.id` from the answer and drops the tokens. It stores none and logs none. So
there is no migration and nothing to refresh.

The approval on Strava stays. Strava then skips the approval page at the next login. Artur can remove the
approval in his Strava settings.

### 5.5 Settings

| Variable | Production | On the Mac (`backend/.env`) |
|---|---|---|
| `STRAVA_CLIENT_ID` | from the Strava API page | the same |
| `STRAVA_CLIENT_SECRET` | from the Strava API page | the same |
| `STRAVA_ATHLETE_ID` | Artur's ID | the same |
| `APP_URL` | `https://multisport-production.up.railway.app` | `http://localhost:5173` |

`APP_URL` builds the callback address. The server does not guess it from the request, because Railway's
proxy and the Vite dev server both change what the server sees.

All four are required, like `APP_PASSWORD`. The app does not start without them. For work that does not
touch the Strava login, invented values are enough on the Mac. Tests set their own invented values.

### 5.6 Code

- `SessionFilter` opens exactly two more paths: `/api/login/strava` and `/api/login/strava/callback`.
  Everything else under `/api` stays closed.
- `application/`: one new Action takes the code, checks the athlete and returns the existing `Session`.
  The 30-day lifetime stays in one place.
- `infrastructure/inbound/`: one resource for the two endpoints, and the state cookie.
- `infrastructure/outbound/`: a Strava client that swaps the code. It uses the JDK's HTTP client.
- `web/`: the button, the divider, the error line and the two links in `LoginScreen.tsx`, the official SVG,
  and `public/privacy.html`.

## 6. What changes for security

- There are now two ways in. The Strava account becomes a key to the dashboard, so it needs a strong
  password of its own.
- To end every session, change `APP_PASSWORD`, as today. This also ends sessions that Strava started.
- To close the Strava way in, delete the Strava API app. The password still works.

## 7. Tests

- **Action:** the right athlete gets a session. Another athlete does not. A Strava failure does not.
- **Resource:** a missing, wrong or old `state` never reaches Strava. Each failure gives its redirect and
  no session cookie.
- **Filter:** the two new paths are open. `/api/login/strava/` and `/api/login/other` stay closed.
- **Integration:** one happy path against a fake Strava server on localhost.
- **Web:** the button links to `/api/login/strava`. Each reason shows its text. An unknown reason shows
  nothing.
- **By hand:** one real login in Chrome and one in Safari, on production.

## 8. Delivery

One PR: backend, web, screenshots, ADR 0017 (it extends ADR 0010) and the README changes.

Artur does these steps **before he merges that PR**, because the app does not start without the variables:

1. Create the app at [strava.com/settings/api](https://www.strava.com/settings/api). Name `Multisport`,
   callback domain `multisport-production.up.railway.app`.
2. Add the four variables in Railway.

## 9. To approve

1. Strava is for login only. Training data stays with Garmin, and no Strava data reaches the coach.
2. The password stays as a backup.
3. Approach A: our own flow, no new dependency.
4. A short public privacy page, because Strava's API Policy asks for one.
