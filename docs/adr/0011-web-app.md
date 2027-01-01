# 0011 — The web app: a desktop dashboard in React + Vite, trail-blaze design

- **Status**: Proposed. Superseded in part by
  [0021](0021-split-the-dashboard-into-pages-with-a-side-menu.md) (one page, no navigation)
- **Date**: 2026-12-02

## Context

Go-live step 6 ([go-live-plan.md](../go-live-plan.md)) needs a web app on top of the JSON API
([ADR 0009](0009-json-api-for-the-engine.md)), behind the login
([ADR 0010](0010-protect-the-api-with-one-password-and-a-session-cookie.md)). It is used mostly on the
desktop browser. **Decided Dec 2, 2026: the web app is a desktop dashboard only.** The phone waits
for the native SwiftUI app (ADR 0007); the web app is not tuned for it.

## Decision

A single-page app in **`web/`**: React 18 + Vite + TypeScript (stack chosen in ADR 0007).

- **One page, no navigation.** A 12-column grid, up to 90 rem wide:
  - row 1 — **Today** (4 columns) beside **Fitness** (8): the two questions of the morning, how am
    I and where is my fitness going;
  - row 2 — **Season**, **Easy vs hard by week** and **Gates to the 70.3** (4 each).
  Below 1000 px wide the sections stack in one column, so a narrow window still works; nothing more
  is done for small screens.
- **Today** is the hero. The verdict is drawn as a **Polish trail blaze** — white, colour, white —
  green for go, yellow for easy, red for rest, grey for no call yet. The word is always on the blaze;
  colour never carries the meaning alone. The body check ("How do the legs feel? Fine / Sore") sends
  `legsSore` with the request, as ADR 0009 says.
- **Fitness** draws fitness and fatigue (CTL / ATL) on one chart and form (TSB) on its own, with a
  zero line — one y-axis per chart. Range buttons (6 weeks to 1 year) scope both fitness sections.
  The charts measure their real width, so text and lines keep their size on a wide screen. A
  crosshair tooltip works with mouse and arrow keys; the daily numbers are also a table.
- **Season** shows the current week in full and 12 weeks ahead, with a stacked bar of hours per
  sport; all weeks on request.
- **Gates** draws the ladder as a trail. A candidate gets a "Mark S1 as passed" button; an open gate a
  quiet "I did S2" link, because race gates (T1, T2) are never detected from data. Both ask once more
  before they write — a confirmation cannot be undone through the API.
- **Section headings hang under a heavy rule**, like a sign on a post — not a grid of cards.
- **Login**: any 401 shows the password screen; after a good password the dashboard loads again.
  There is no logout (ADR 0010 has none).
- **Coming back to the tab loads again**, so a dashboard left open overnight does not show
  yesterday's call.
- **Charts are hand-drawn SVG.** Two line charts and a few bars do not justify a chart library.
- **Design tokens** in `styles.css`, with light and dark chosen, not inverted. Sport colours and the
  zone ramp come from a validated palette (colour-blind separation checked); the blaze colours are
  reserved for the verdict.
- **Type**: Barlow / Barlow Condensed, a signage face, bundled through `@fontsource` — no request to
  Google at runtime.

## Alternatives considered

- **Recharts / Chart.js** — less code for the charts, more weight and less control over the marks
  and the tooltip; iron-trainer uses Recharts, but two charts are cheap to draw.
- **React Router** — four tabs with no parameters; the hash does it.
- **A component library** (MUI, Tailwind UI) — fast, but every app looks the same, and the blaze is
  the point of this one.
- **Server-rendered pages** (Qute) — ruled out in ADR 0007: the iPhone app needs the JSON API anyway.
- **Phone-first with tabs, plus a desktop grid** — the first build was phone-first; dropped on
  Dec 2, 2026 for one desktop layout. Two layouts would double the UI work before the native app
  makes the phone one redundant.

## Consequences

- `src/api.ts` copies the API types by hand. A change to ADR 0009 means a change in three places:
  the ADR, the backend, `api.ts`.
- **Serving it** is go-live step 7: build `web/` and let Quarkus serve `dist/` from
  `META-INF/resources`, so the app and the API share one origin and the `SameSite=Strict` cookie works.
  Until then, `npm run dev` proxies `/api` to `quarkusDev`.
- The session cookie is `Secure`. Chrome and Firefox accept it on `http://localhost`; Safari may not.
- **On a phone** the page works (one column) but is not designed for it. Until the SwiftUI app, the
  morning call on the phone means opening the dashboard in a browser.
- No offline mode: without the network, the app shows the error and a "Try again" button.

## Implementation notes

- `web/src/api.ts` — types + one `request` function: 401 → `NotLoggedInError`, other errors →
  `ApiError` with the server's `message`.
- `web/src/useLoad.ts` — loading with "keep the last data while reloading", so the screen never jumps.
- `web/src/LineChart.tsx` — the SVG chart; end labels push apart when two lines end close together.
- `web/src/panels/` — the dashboard sections; `App.tsx` lays them out and owns the fitness range.
- `web/public/icon.svg` — the favicon (the blaze).

## Verification

- 17 tests (Vitest + Testing Library): the API client (401, error message, query parameters), every
  section against fixtures, the whole dashboard, the fitness range, the reload on return to the tab,
  and the login flow (401 → login → dashboard; wrong password shows the server message). Breaking
  the code on purpose made tests fail.
- `fixtures/season.json` is real output of the engine (85 weeks from 30 Nov 2026).
- `npm run build` passes `tsc`; the bundle is ~52 KB of JS gzipped.
- The dashboard looked at in a browser at 1440 × 900, light and dark.
- **Not done**: a run against the real backend with real data. Do it with `quarkusDev` + ingest before
  go-live step 7.
