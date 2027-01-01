import { act, render, screen, waitFor, within } from '@testing-library/react'
import userEvent from '@testing-library/user-event'
import { afterEach, beforeEach, describe, expect, it, vi } from 'vitest'
import { api, ApiError, NotLoggedInError } from '../api'
import { App } from '../App'
import { LineChart } from '../LineChart'
import { FitnessCharts, IntensityWeeks } from '../panels/FitnessPanels'
import { GatesPanel } from '../panels/GatesPanel'
import { SeasonPanel } from '../panels/SeasonPanel'
import fitness from './fixtures/fitness.json'
import gates from './fixtures/gates.json'
import season from './fixtures/season.json'
import today from './fixtures/today.json'
import week from './fixtures/week.json'
import { json, mockFetch } from './mockFetch'
import { mockSystemTheme } from './mockSystemTheme'

const garminSync = {
  enabled: true,
  running: false,
  lastSyncAt: new Date(2026, 11, 9, 7, 31).toISOString(),
  lastFailure: null,
  lastSuccessAt: new Date(2026, 11, 9, 7, 31).toISOString(),
}

const dashboardRoutes = {
  'GET /api/today': () => json(200, today),
  'GET /api/season': () => json(200, season),
  'GET /api/fitness': () => json(200, fitness),
  'GET /api/gates': () => json(200, gates),
  'GET /api/garmin-sync': () => json(200, garminSync),
  'GET /api/weeks/2026-12-07/sessions': () => json(200, week),
  'GET /api/time-off': () => json(200, []),
}

const loggedOutRoutes = Object.fromEntries(
  Object.keys(dashboardRoutes).map((route) => [route, () => json(401, { message: 'Not logged in.' })]),
)

beforeEach(() => {
  vi.useFakeTimers({ toFake: ['Date'], now: new Date(2026, 11, 9, 9, 0) })
})

afterEach(() => {
  vi.useRealTimers()
  window.history.replaceState(null, '', '/')
})

describe('api', () => {
  it('turns a 401 into NotLoggedInError with the server message', async () => {
    // given
    mockFetch({ 'GET /api/today': () => json(401, { message: 'Not logged in.' }) })

    // when
    const result = api.getToday()

    // then
    await expect(result).rejects.toThrow(NotLoggedInError)
    await expect(result).rejects.toThrow('Not logged in.')
  })

  it('turns other errors into ApiError with status and message', async () => {
    // given
    mockFetch({ 'POST /api/gates/S1/confirmation': () => json(409, { message: 'Gate S1 is already confirmed.' }) })

    // when
    const error = await api.createGateConfirmation('S1').catch((caught) => caught)

    // then
    expect(error).toBeInstanceOf(ApiError)
    expect(error.status).toBe(409)
    expect(error.message).toBe('Gate S1 is already confirmed.')
  })

  it('sends legsSore only when it is set', async () => {
    // given
    const fetchMock = mockFetch({ 'GET /api/today': () => json(200, today) })

    // when
    await api.getToday()
    await api.getToday(true)

    // then
    expect(fetchMock.mock.calls.map((call) => call[0])).toEqual(['/api/today', '/api/today?legsSore=true'])
  })
})

describe('Garmin sync', () => {
  const lastSuccessAt = new Date(2026, 11, 8, 21, 31).toISOString()

  it.each([
    [{}, 'Garmin synced today 07:31'],
    [{ lastSyncAt: lastSuccessAt }, 'Garmin synced 8 Dec, 21:31'],
    [
      { lastFailure: 'GARMIN_UNAVAILABLE', lastSuccessAt },
      'Garmin sync failed today 07:31. Last good sync: 8 Dec, 21:31.',
    ],
    [{ lastFailure: 'UNEXPECTED', lastSuccessAt: null }, 'Garmin sync failed today 07:31.'],
    [{ lastSyncAt: null, lastSuccessAt: null }, 'Garmin has not synced yet.'],
    [{ running: true }, 'Garmin is syncing…'],
    [{ enabled: false }, 'Garmin sync is off: the app has no key.'],
  ])('shows the state %j in the header', async (state, message) => {
    // given
    mockFetch({ ...dashboardRoutes, 'GET /api/garmin-sync': () => json(200, { ...garminSync, ...state }) })

    // when
    render(<App />)

    // then
    expect(await screen.findByText(message)).toBeInTheDocument()
  })

  it('links to the key page when Garmin refuses the key', async () => {
    // given
    mockFetch({
      ...dashboardRoutes,
      'GET /api/garmin-sync': () => json(200, { ...garminSync, lastFailure: 'KEY_REFUSED' }),
    })

    // when
    render(<App />)

    // then
    expect(await screen.findByRole('link', { name: 'Create a new one.' })).toHaveAttribute(
      'href',
      'https://connect.garmin.com/app/settings/personalApiToken',
    )
  })
})

describe('Sync now', () => {
  it('starts a sync, waits for its end and loads the new data', async () => {
    // given
    const syncedAt = new Date(2026, 11, 9, 8, 59).toISOString()
    const syncs = [garminSync, { ...garminSync, running: true }, { ...garminSync, lastSyncAt: syncedAt }]
    const fetchMock = mockFetch({
      ...dashboardRoutes,
      'GET /api/garmin-sync': () => json(200, syncs.length > 1 ? syncs.shift() : syncs[0]),
      'POST /api/garmin-sync': () => json(204),
    })
    render(<App />)
    await screen.findByText('Garmin synced today 07:31')

    // when
    await userEvent.click(screen.getByRole('button', { name: 'Sync now' }))

    // then
    expect(await screen.findByText('Garmin is syncing…')).toBeInTheDocument()
    expect(screen.getByRole('button', { name: 'Sync now' })).toBeDisabled()
    expect(await screen.findByText('Garmin synced today 08:59', {}, { timeout: 4000 })).toBeInTheDocument()
    expect(screen.getByRole('button', { name: 'Sync now' })).toBeEnabled()
    for (const path of ['/api/today', '/api/fitness', '/api/gates', '/api/weeks/2026-12-07/sessions']) {
      await waitFor(() => expect(fetchMock.mock.calls.filter(([url]) => url.split('?')[0] === path)).toHaveLength(2))
    }
  })

  it('keeps waiting when one status request fails', async () => {
    // given
    const answers = [
      json(200, { ...garminSync, running: true }),
      json(502),
      json(200, { ...garminSync, lastSyncAt: new Date(2026, 11, 9, 8, 59).toISOString() }),
    ]
    mockFetch({ ...dashboardRoutes, 'GET /api/garmin-sync': () => (answers.length > 1 ? answers.shift()! : answers[0]) })

    // when
    render(<App />)

    // then
    expect(await screen.findByText('Garmin synced today 08:59', {}, { timeout: 8000 })).toBeInTheDocument()
  }, 10_000)

  it('shows why the server refuses a sync', async () => {
    // given
    const message = 'Wait 5 minutes between two manual syncs.'
    mockFetch({ ...dashboardRoutes, 'POST /api/garmin-sync': () => json(429, { message }) })
    render(<App />)

    // when
    await userEvent.click(await screen.findByRole('button', { name: 'Sync now' }))

    // then
    expect(await screen.findByRole('alert')).toHaveTextContent(message)
  })

  it('has no button without a key', async () => {
    // given
    mockFetch({ ...dashboardRoutes, 'GET /api/garmin-sync': () => json(200, { ...garminSync, enabled: false }) })

    // when
    render(<App />)

    // then
    await screen.findByText('Garmin sync is off: the app has no key.')
    expect(screen.queryByRole('button', { name: 'Sync now' })).not.toBeInTheDocument()
  })
})

describe('Readiness', () => {
  it('shows the verdict on the blaze, the reasons and the load figures', async () => {
    // given
    mockFetch(dashboardRoutes)

    // when
    render(<App />)

    // then
    expect(await screen.findByText('Easy')).toBeInTheDocument()
    expect(screen.getByText('HRV is below your normal band last night.')).toBeInTheDocument()
    expect(screen.getByText('1.32×')).toBeInTheDocument()
  })

  it('asks the server again with legsSore when the legs are sore', async () => {
    // given
    const fetchMock = mockFetch(dashboardRoutes)
    render(<App />)
    await screen.findByText('Easy')

    // when
    await userEvent.click(screen.getByRole('button', { name: 'Sore' }))

    // then
    expect(fetchMock).toHaveBeenLastCalledWith('/api/today?legsSore=true', expect.anything())
    expect(screen.getByRole('button', { name: 'Sore' })).toHaveAttribute('aria-pressed', 'true')
  })
})

const qualityRide = {
  date: '2026-12-09',
  kind: 'QUALITY_RIDE',
  sport: 'CYCLING',
  hard: true,
  durationS: 4500,
  runDistanceM: null,
  qualityRun: false,
  title: 'Sweet spot 3 × 12 min',
  description: 'The key ride of the week.',
  steps: [
    { type: 'WARMUP', durationS: 900, distanceM: null, target: { type: 'HR_ZONE', zone: 2 }, count: null, steps: [], sport: null, note: null },
    {
      type: 'REPEAT',
      durationS: null,
      distanceM: null,
      target: null,
      count: 3,
      steps: [
        { type: 'INTERVAL', durationS: 720, distanceM: null, target: { type: 'POWER_ZONE', zone: 4 }, count: null, steps: [], sport: null, note: null },
        { type: 'RECOVERY', durationS: 300, distanceM: null, target: { type: 'POWER_ZONE', zone: 1 }, count: null, steps: [], sport: null, note: null },
      ],
      sport: null,
      note: null,
    },
  ],
}

const easyRide = { ...qualityRide, kind: 'EASY_RIDE', hard: false, durationS: 3600, title: 'Easy ride', description: null, steps: [] }

describe("Today's session", () => {
  it('shows the steps, the coach note and an easy swap when readiness says easy', async () => {
    // given
    mockFetch({
      ...dashboardRoutes,
      'GET /api/today': () => json(200, { ...today, sessions: [{ session: qualityRide, call: 'GO_EASY', swap: easyRide }] }),
      'GET /api/weeks/2026-12-07/sessions': () =>
        json(200, { ...week, sessions: week.sessions.map((session) => (session.date === '2026-12-09' ? qualityRide : session)) }),
    })

    // when
    render(<App />)

    // then
    expect(await screen.findByRole('heading', { name: /Sweet spot 3 × 12 min/ })).toBeInTheDocument()
    expect(await screen.findByText(/Swap it for: Easy ride, 1 h, HR zone 2\./)).toBeInTheDocument()
    expect(screen.getByText('Go easy')).toBeInTheDocument()
    expect(screen.getByText('15 min warm-up · HR zone 2')).toBeInTheDocument()
    expect(screen.getByText('12 min interval · power zone 4')).toBeInTheDocument()
    expect(screen.getByText('Coach: The key ride of the week.')).toBeInTheDocument()
  })

  it('shows another day when it is picked in the week, then goes back to today', async () => {
    // given
    mockFetch(dashboardRoutes)
    render(<App />)
    await screen.findByRole('heading', { name: 'Drills' })

    // when
    await userEvent.click(within(screen.getByRole('listitem', { name: 'Fri 11 Dec' })).getByRole('button'))

    // then
    expect(screen.getByRole('heading', { name: 'Friday 11 December' })).toBeInTheDocument()
    expect(screen.getByRole('heading', { name: /Strength A/ })).toBeInTheDocument()
    await userEvent.click(screen.getByRole('button', { name: 'Back to today' }))
    expect(screen.getByRole('heading', { name: "Today's session" })).toBeInTheDocument()
  })

  it('still shows the plan when readiness cannot be loaded', async () => {
    // given
    mockFetch({ ...dashboardRoutes, 'GET /api/today': () => json(500) })

    // when
    render(<App />)

    // then
    expect(await screen.findByRole('heading', { name: 'Drills' })).toBeInTheDocument()
    expect(screen.queryByText('Go')).not.toBeInTheDocument()
  })
})

describe('Season', () => {
  it('shows this week, then 12 weeks ahead with a way to see all', async () => {
    // given
    mockFetch({ 'GET /api/season': () => json(200, season) })

    // when
    render(<SeasonPanel />)

    // then
    expect(await screen.findByText(/Week 10 of the season/)).toBeInTheDocument()
    expect(document.querySelectorAll('.week-row')).toHaveLength(12)
    await userEvent.click(screen.getByRole('button', { name: `Show all ${season.weeks.length - 1} weeks` }))
    expect(document.querySelectorAll('.week-row')).toHaveLength(season.weeks.length - 1)
  })
})

describe('This week', () => {
  it('shows each session under its day, today marked and the warnings', async () => {
    // given
    mockFetch(dashboardRoutes)

    // when
    render(<App />)

    // then
    const tuesday = await screen.findByRole('listitem', { name: 'Tue 8 Dec' })
    expect(tuesday).toHaveTextContent('Ride 1 h 15quality')
    expect(tuesday).toHaveTextContent('Sweet spot 3 × 12 min')
    expect(tuesday).toHaveClass('past')
    expect(screen.getByRole('listitem', { name: 'Wed 9 Dec' })).toHaveTextContent('TodaySwim 45 min')
    expect(screen.getByRole('listitem', { name: 'Sun 13 Dec' })).toHaveTextContent('Rest')
    expect(screen.getByText('Load week · 3.6 h planned of 10.5 h')).toBeInTheDocument()
    expect(screen.getByText('No long ride (or brick) this week.')).toBeInTheDocument()
  })

  it('asks for the week of the Monday before today', async () => {
    // given
    vi.setSystemTime(new Date(2026, 11, 13, 9, 0))
    const fetchMock = mockFetch(dashboardRoutes)

    // when
    render(<App />)

    // then
    await screen.findByText('Load week · 3.6 h planned of 10.5 h')
    expect(fetchMock.mock.calls.map((call) => call[0])).toContain('/api/weeks/2026-12-07/sessions')
  })

  it('says when the coach has not written the week yet', async () => {
    // given
    mockFetch({
      ...dashboardRoutes,
      'GET /api/weeks/2026-12-07/sessions': () =>
        json(200, { ...week, plannedHours: { swim: 0, bike: 0, run: 0, strength: 0, total: 0 }, sessions: [], findings: [] }),
    })

    // when
    render(<App />)

    // then
    expect(await screen.findAllByText('No plan for this week yet. The coach writes it.')).toHaveLength(2)
  })

  it('offers a retry when the week cannot be loaded', async () => {
    // given
    mockFetch({ ...dashboardRoutes, 'GET /api/weeks/2026-12-07/sessions': () => json(500) })

    // when
    render(<App />)

    // then
    expect((await screen.findAllByRole('alert'))[0]).toHaveTextContent('The server answered 500.')
    expect(screen.getAllByRole('button', { name: 'Try again' }).length).toBeGreaterThan(0)
  })
})

describe('Fitness', () => {
  it('draws both charts from the fitness data', () => {
    // when
    render(<FitnessCharts fitness={fitness as never} timeOff={[]} />)

    // then
    expect(screen.getByRole('img', { name: /Fitness and fatigue/ })).toBeInTheDocument()
    expect(screen.getByRole('img', { name: /Form \(TSB\)/ })).toBeInTheDocument()
  })

  it('lists one row per intensity week, newest first', () => {
    // when
    render(<IntensityWeeks fitness={fitness as never} />)

    // then
    const rows = document.querySelectorAll('.week-row')
    expect(rows).toHaveLength(fitness.weeks.length)
    expect(rows[0]).toHaveTextContent('30 Nov')
  })
})

describe('LineChart', () => {
  it('shows every series value for the day picked with the arrow keys', async () => {
    // given
    render(
      <LineChart
        title="Test chart"
        dates={['2026-11-01', '2026-11-02', '2026-11-03']}
        series={[
          { label: 'Fitness', color: 'blue', values: [40, 41, 42] },
          { label: 'Fatigue', color: 'orange', values: [50, 55, 48] },
        ]}
      />,
    )
    const chart = screen.getByRole('img', { name: /Test chart/ })

    // when
    chart.focus()
    await userEvent.keyboard('{ArrowLeft}')

    // then
    expect(screen.getByText('2 Nov')).toBeInTheDocument()
    expect(screen.getByText('41.0')).toBeInTheDocument()
    expect(screen.getByText('55.0')).toBeInTheDocument()
  })
})

describe('Gates', () => {
  it('confirms a candidate after asking, then loads the gates again', async () => {
    // given
    const fetchMock = mockFetch({
      'GET /api/gates': () => json(200, gates),
      'POST /api/gates/S1/confirmation': () => json(201, { gateKey: 'S1', confirmedOn: '2026-12-02' }),
    })
    render(<GatesPanel syncCount={0} />)
    await userEvent.click(await screen.findByRole('button', { name: 'Mark S1 as passed' }))

    // when
    await userEvent.click(screen.getByRole('button', { name: 'Yes, I did S1' }))

    // then
    expect(fetchMock).toHaveBeenCalledWith('/api/gates/S1/confirmation', expect.objectContaining({ method: 'POST' }))
    expect(fetchMock.mock.calls.filter((call) => call[0] === '/api/gates')).toHaveLength(2)
  })

  it('lets a race gate be marked passed, although data never proposes it', async () => {
    // given
    mockFetch({ 'GET /api/gates': () => json(200, gates) })

    // when
    render(<GatesPanel syncCount={0} />)

    // then
    expect(await screen.findByRole('button', { name: 'I did T1' })).toBeInTheDocument()
  })

  it('shows the go / no-go and this week’s breach', async () => {
    // given
    mockFetch({ 'GET /api/gates': () => json(200, gates) })

    // when
    render(<GatesPanel syncCount={0} />)

    // then
    expect(await screen.findByText('Go / no-go: Not decided yet')).toBeInTheDocument()
    expect(screen.getByText(/averaged HR 146 with no ride before it/)).toBeInTheDocument()
  })
})

describe('Dashboard', () => {
  it('shows all seven sections on one page', async () => {
    // given
    mockFetch(dashboardRoutes)

    // when
    render(<App />)

    // then
    expect(await screen.findByText('Easy')).toBeInTheDocument()
    expect(await screen.findByText(/Week 10 of the season/)).toBeInTheDocument()
    expect(await screen.findByRole('img', { name: /Fitness and fatigue/ })).toBeInTheDocument()
    expect(await screen.findByText('Go / no-go: Not decided yet')).toBeInTheDocument()
    expect(screen.getByRole('heading', { name: 'Easy vs hard, by week' })).toBeInTheDocument()
    expect(await screen.findByText('No long ride (or brick) this week.')).toBeInTheDocument()
  })

  it('asks for the chosen fitness range', async () => {
    // given
    const fetchMock = mockFetch(dashboardRoutes)
    render(<App />)
    await screen.findByRole('img', { name: /Fitness and fatigue/ })

    // when
    await userEvent.click(screen.getByRole('button', { name: '6 weeks' }))

    // then
    const lastFitnessUrl = String(fetchMock.mock.calls.filter((call) => String(call[0]).startsWith('/api/fitness')).at(-1)![0])
    const params = new URL(lastFitnessUrl, 'http://localhost').searchParams
    const days = (Date.parse(params.get('to')!) - Date.parse(params.get('from')!)) / 86_400_000
    expect(days).toBe(42)
  })

  it('loads today again when the tab comes back into view', async () => {
    // given
    const fetchMock = mockFetch(dashboardRoutes)
    render(<App />)
    await screen.findByText('Easy')
    const todayCalls = () => fetchMock.mock.calls.filter((call) => String(call[0]).startsWith('/api/today')).length
    const callsBefore = todayCalls()

    // when
    await act(async () => {
      document.dispatchEvent(new Event('visibilitychange'))
    })

    // then
    expect(todayCalls()).toBe(callsBefore + 1)
  })

  it('shows the login screen after logging out', async () => {
    // given
    const fetchMock = mockFetch({ ...dashboardRoutes, 'DELETE /api/session': () => json(204) })
    render(<App />)
    await screen.findByText('Easy')

    // when
    await userEvent.click(screen.getByRole('button', { name: 'Log out' }))

    // then
    expect(await screen.findByRole('link', { name: 'Connect with Strava' })).toBeInTheDocument()
    expect(fetchMock).toHaveBeenCalledWith('/api/session', expect.objectContaining({ method: 'DELETE' }))
  })

  it('shows the login screen when the session had already ended at the logout', async () => {
    // given
    mockFetch({ ...dashboardRoutes, 'DELETE /api/session': () => json(401, { message: 'Not logged in.' }) })
    render(<App />)
    await screen.findByText('Easy')

    // when
    await userEvent.click(screen.getByRole('button', { name: 'Log out' }))

    // then
    expect(await screen.findByRole('link', { name: 'Connect with Strava' })).toBeInTheDocument()
  })

  it('stays on the dashboard and says so when the logout fails', async () => {
    // given
    mockFetch({ ...dashboardRoutes, 'DELETE /api/session': () => json(500) })
    render(<App />)
    await screen.findByText('Easy')

    // when
    await userEvent.click(screen.getByRole('button', { name: 'Log out' }))

    // then
    expect(await screen.findByRole('alert')).toHaveTextContent('You are still logged in. The server answered 500.')
    expect(screen.getByText('Easy')).toBeInTheDocument()
  })

  it('shows the Strava login on 401', async () => {
    // given
    mockFetch(loggedOutRoutes)

    // when
    render(<App />)

    // then
    const login = await screen.findByRole('link', { name: 'Connect with Strava' })
    expect(login).toHaveAttribute('href', '/api/login/strava')
    expect(screen.getByRole('link', { name: 'Privacy' })).toHaveAttribute('href', '/privacy.html')
    expect(screen.queryByRole('alert')).not.toBeInTheDocument()
  })

  it.each([
    ['denied', 'You did not approve the Strava login.'],
    ['expired', 'The Strava login took too long. Try again.'],
    ['not-allowed', 'This Strava account has no access.'],
    ['failed', 'Strava did not answer as expected. Try again later.'],
  ])('says why the Strava login failed: %s', async (reason, message) => {
    // given
    mockFetch(loggedOutRoutes)
    window.history.replaceState(null, '', `/?login=${reason}`)

    // when
    render(<App />)

    // then
    expect(await screen.findByRole('alert')).toHaveTextContent(message)
    expect(window.location.search).toBe('')
  })

  it.each(['made-up', 'toString'])('shows no message for the unknown reason %s', async (reason) => {
    // given
    mockFetch(loggedOutRoutes)
    window.history.replaceState(null, '', `/?login=${reason}`)

    // when
    render(<App />)

    // then
    await screen.findByRole('link', { name: 'Connect with Strava' })
    expect(screen.queryByRole('alert')).not.toBeInTheDocument()
  })
})

describe('Theme', () => {
  it('turns on light mode over a dark system and remembers it', async () => {
    // given
    vi.stubGlobal('matchMedia', mockSystemTheme('dark').matchMedia)
    mockFetch(dashboardRoutes)
    render(<App />)

    // when
    await userEvent.click(screen.getByRole('button', { name: 'Light mode' }))

    // then
    expect(screen.getByRole('button', { name: 'Dark mode' })).toBeInTheDocument()
    expect(document.documentElement.dataset.theme).toBe('light')
    expect(localStorage.getItem('theme')).toBe('light')
  })

  it('follows the system until a mode is chosen', async () => {
    // given
    const systemTheme = mockSystemTheme('light')
    vi.stubGlobal('matchMedia', systemTheme.matchMedia)
    mockFetch(dashboardRoutes)
    render(<App />)
    expect(screen.getByRole('button', { name: 'Dark mode' })).toBeInTheDocument()

    // when
    act(() => systemTheme.change('dark'))

    // then
    expect(screen.getByRole('button', { name: 'Light mode' })).toBeInTheDocument()
    expect(document.documentElement.dataset.theme).toBeUndefined()
  })
})
