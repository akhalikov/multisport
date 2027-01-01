# 0010 — Protect the API with one password and a signed session cookie

- **Status**: Superseded in part by [0017](0017-log-in-with-strava-only.md) (the password)
- **Date**: 2026-12-02

## Context

Go-live step 5 ([go-live-plan.md](../go-live-plan.md)) puts a login in front of the API from ADR 0009.
ADR 0008 already chose the shape: one password, a session cookie, and the secret in Railway's
environment. The app will have a public HTTPS address. It holds health data. One person uses the app.
The design needs no user table and no user name.

The task sets three rules:

- The only secret is the `APP_PASSWORD` environment variable.
- After the login, the browser keeps a session cookie.
- Every path under `/api` needs the cookie, except the login. `/q/health` stays open.

## Decision

Every request to `/api` needs a valid session cookie. `POST /api/login` is the only exception. The
cookie holds its own end time and a signature. The server stores no sessions.

| Request | Answer |
|---|---|
| `POST /api/login` with the right password | 204 and a `Set-Cookie` header |
| `POST /api/login` with a wrong password | 401 `{"message": "Wrong password."}` |
| Another request under `/api`, with a valid cookie | The answer from ADR 0009 |
| Another request under `/api`, without one | 401 `{"message": "Not logged in."}` |
| `/q/health` | Open |

The login body is `{"password": "..."}`. The 204 answer has no body.

### The cookie

- **Name**: `multisport_session`.
- **Value**: `<expiresAt>.<signature>`. `expiresAt` is the end of the session in epoch seconds
  (seconds since 1970-01-01 UTC).
- **Signature**: an HMAC-SHA256 signature (a hash made with a secret key) of `expiresAt` written as
  decimal digits, in base64url without padding. The key is the bytes of `APP_PASSWORD`. Only a holder
  of the password can make a valid signature.
- **Attributes**: `Path=/`, `Max-Age` (the seconds left), `Secure`, `HttpOnly` and `SameSite=Strict`.
- **Lifetime**: 30 days from the login. Nothing extends a session. A new login starts 30 new days.

### The check

`SessionFilter` runs before the router picks a resource. No resource can skip it.

- A path is protected when it is `/api` or starts with `/api/`.
- One path is open: exactly `/api/login`. `/api/login/` with a slash at the end is protected.
- A protected request passes when the cookie has a right signature and an end time in the future.
- An unknown path under `/api` gives 401 without a cookie. The answer does not show which paths exist.
- Only `SessionFilter` lists open paths. A new resource under `/api` is protected from its first request.

### The password

`APP_PASSWORD` has no default. The app does not start when it is missing or empty. Railway holds it as a
variable (go-live step 7). On the Mac it lives in the git-ignored `backend/.env`.

## Alternatives considered

- **Sessions stored on the server** (in memory or in a Postgres table). It can end one session on
  demand. But memory is lost at each restart. A table needs a migration and a clean-up job. The signed
  cookie needs neither.
- **A second secret, `SESSION_SECRET`, as the signing key.** A leaked cookie would then not help to guess
  the password. The cost is a second variable to set. The task asks for one secret.
- **Quarkus security** (form login or a custom mechanism). It needs the security extension and an
  identity store with a user name. This app has one password and no user name.
- **HTTP Basic authentication.** It needs no code. But the browser sends the password with every
  request, and the page cannot log out.
- **OAuth or OpenID Connect.** The plan says "no OAuth yet". It needs an identity provider and more
  settings. Revisit it when a second person uses the app.
- **A "login required" mark on each resource.** A new resource without the mark would be open. The filter
  protects all of `/api` unless the code lists a path as open.

## Consequences

- **Use a long random password.** The password is also the signing key. Someone who copies a cookie can
  guess the password on their own computer. The server cannot see or limit these guesses. A random
  password of 20 or more characters makes them useless. Make one with `openssl rand -hex 24`.
- **Nothing limits wrong passwords.** An attacker can send guesses to `POST /api/login` as fast as the
  server answers. A long random password makes this harmless. A weak password does not.
- **A session cannot end early.** There is no logout endpoint and no list of sessions. A cookie works
  until its end time. To end every session, change `APP_PASSWORD` and deploy again. Do this when a phone
  is lost. A Log out button in the web app (step 6) needs a new endpoint, because only the server can
  delete a `HttpOnly` cookie.
- **A session lasts 30 days and never extends.** The athlete logs in again every 30 days on each device.
  A sliding end time would need a new cookie on every request. Nothing needs it yet.
- **The cookie needs HTTPS, or a browser that accepts `Secure` cookies on `http://localhost`.** A browser
  does not store a `Secure` cookie from plain HTTP. A phone on the home network cannot log in to a dev
  server over plain HTTP. Chrome and Firefox accept the cookie on `http://localhost`. Safari may not. No
  browser was tried.
- **`SameSite=Strict` also guards the `POST` that confirms a gate.** The browser sends the cookie only
  when the request starts from this site. A page on another site cannot confirm a gate for the athlete.
- **The web files stay public.** Only `/api` is protected. The HTML and JavaScript hold no data. The web
  app (step 6) must show a login form when `/api` answers 401.
- **There is still one athlete.** ADR 0009 says step 5 replaces the only row in `athletes` with "the
  logged-in athlete". One password names no athlete. The API keeps serving the only row. A second person
  needs a user table and a new ADR.
- **ADR 0009 rule 6 gains one status.** The login adds 401, with the same `{"message": "..."}` body. The
  filter answers 401 in that shape too.
- **The app needs `APP_PASSWORD` to start, also in dev mode.** Put it in `backend/.env` for
  `./gradlew quarkusDev`. Set it in Railway before go-live step 7 deploys. The tests set their own
  (`%test.app.password`). A default in the source would put a known password in the repository.

## Implementation notes

- Packages follow `backend/CLAUDE.md`. `CreateSessionAction` is in `application/`. `SessionCookie`,
  `SessionFilter`, `LoginResource` and `LoginRequest` are in `infrastructure/inbound/`.
- `CreateSessionAction.create(Params(password))` returns a `Session` that ends 30 days from now. It throws
  `InvalidPasswordException` for a wrong password. `UseCaseExceptionMapper` turns that into 401.
- The action hashes both passwords with SHA-256. It compares the two digests with `MessageDigest.isEqual`.
  Both digests have the same length, so the time of the check does not depend on the input.
- `SessionCookie.isValid` compares the signature the same way. Then it checks the end time against the
  `Clock` bean.
- `SessionFilter` is a `@ServerRequestFilter(preMatching = true)`. It reads the normalized path from
  `uriInfo`.
- `LoginResource.PATH` is the one constant that the resource and the filter share.
- `app.password` is a `@ConfigProperty`. Quarkus maps it to the `APP_PASSWORD` variable.
- `TestSession` (test code only) logs in with the production classes. The four resource tests call
  `testSession.given()` instead of `given()`.
- `ApiProtectionTest` is an integration test with a negative case. This breaks the rule that error cases
  are unit tests. A unit test cannot show that Quarkus runs the filter. The tests with a cookie would
  still pass if the filter were not registered.

## Verification

Checked on Dec 2, 2026.

- `./gradlew test` passes: 92 tests, no failure. There were 67 before this step. The 25 new tests cover
  the action (3), the cookie (11), the filter (7), the login over HTTP (1), the 401 and the open health
  check over HTTP (2) and the mapping of the new error (1).
- The code came before the tests, so there was no failing run first. A check replaced it. Seven
  deliberate breaks each made at least one test fail:
  1. The filter protects no path.
  2. The filter also opens every path that starts with `/api/login`.
  3. The cookie never expires.
  4. The cookie signature is not checked.
  5. The cookie loses `Secure`.
  6. The cookie uses `SameSite=Lax`.
  7. The action accepts every password.
- A throwaway test sent 41 odd request targets over a raw socket, so no HTTP client could tidy the path
  first. Examples are `//api/season`, `/api/../api/season`, `/%61pi/season`, `/api%2Fseason`,
  `/api;x=1/season` and `/api/login/../season`. Every target that gave 200 with a valid cookie gave 401
  without one. `HEAD`, `OPTIONS`, `DELETE`, `PUT`, `PATCH` and `TRACE` on `/api/season` gave 401 without a
  cookie. The test is deleted.
- The packaged app starts with `APP_PASSWORD` set. It stops at start when the variable is missing or empty.
- **Not done:** a login against the packaged app, and a login in a real browser (Chrome, and Safari on
  the iPhone). Do both before go-live step 7: log in, call `/api/today` with the cookie, then call it
  without. Also send a login body that is not JSON, or that has no `password`. Its answer comes from the
  framework and was not checked.
