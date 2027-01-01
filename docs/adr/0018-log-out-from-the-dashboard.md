# 0018 — Log out from the dashboard

- **Status**: Proposed
- **Date**: 2027-01-01

## Context

A login lasts 30 days ([ADR 0017](0017-log-in-with-strava-only.md)) and there is no way to end it. The
browser cannot delete the session cookie itself, because the cookie is `HttpOnly`.

## Decision

`DELETE /api/session` removes the session cookie and answers 204. Without a valid session it answers 401,
like every other path under `/api`. The dashboard has a **Log out** button next to the date. It calls this
path and then shows the login screen.

Logging out ends the session in this browser only.

## Alternatives considered

- **Store sessions in the database, so that a logout ends them on the server** — a table and a read on
  every request, for one athlete. A new `SESSION_SECRET` already ends every session at once.
- **`GET /api/logout` as a plain link** — a GET should not change anything, and browsers
  may load links ahead of a click.
- **Also revoke the access at Strava** — the backend does not keep the Strava token, and the next login
  would ask for approval again. The privacy page says how to remove the access.

## Consequences

- A cookie that someone copied before the logout still works until its 30 days end. Changing
  `SESSION_SECRET` stops it.
- After a logout, **Connect with Strava** logs in again without a password while the browser is still
  logged in to Strava.

## Implementation notes

- `SessionResource`, `SessionCookie.delete()`, `web/src/LogoutButton.tsx`.
- When the logout fails, the button says that you are still logged in.

## Verification

- `SessionResourceTest` and the logout tests in `web/src/test/app.test.tsx`.
- Packaged app in Chromium: after **Log out** the cookie is gone, and a reload shows the login screen.
