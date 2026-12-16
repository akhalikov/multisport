import { act, render, screen } from '@testing-library/react'
import userEvent from '@testing-library/user-event'
import { describe, expect, it } from 'vitest'
import { api, ApiError, NotLoggedInError } from '../api'
import { App } from '../App'
import { LineChart } from '../LineChart'
import { FitnessCharts, IntensityWeeks } from '../panels/FitnessPanels'
import { GatesPanel } from '../panels/GatesPanel'
import { SeasonPanel } from '../panels/SeasonPanel'
import { TodayPanel } from '../panels/TodayPanel'
import { WeekPanel } from '../panels/WeekPanel'
import { mondayOf, toIsoDate } from '../format'
import fitness from './fixtures/fitness.json'
import gates from './fixtures/gates.json'
import season from './fixtures/season.json'
import today from './fixtures/today.json'
import week from './fixtures/week.json'
import { json, mockFetch } from './mockFetch'

const dashboardRoutes = {
  'GET /api/today': () => json(200, today),
  'GET /api/season': () => json(200, season),
  'GET /api/fitness': () => json(200, fitness),
  'GET /api/gates': () => json(200, gates),
  [`GET /api/weeks/${mondayOf(toIsoDate(new Date()))}/sessions`]: () => json(200, week),
}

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

describe('Today', () => {
  it('shows the verdict on the blaze and the reasons', async () => {
    // given
    mockFetch({ 'GET /api/today': () => json(200, today) })

    // when
    render(<TodayPanel />)

    // then
    expect(await screen.findByText('Easy')).toBeInTheDocument()
    expect(screen.getByText('HRV is below your normal band last night.')).toBeInTheDocument()
    expect(screen.getByText('1.32×')).toBeInTheDocument()
  })

  it('asks the server again with legsSore when the legs are sore', async () => {
    // given
    const fetchMock = mockFetch({ 'GET /api/today': () => json(200, today) })
    render(<TodayPanel />)
    await screen.findByText('Easy')

    // when
    await userEvent.click(screen.getByRole('button', { name: 'Sore' }))

    // then
    expect(fetchMock).toHaveBeenLastCalledWith('/api/today?legsSore=true', expect.anything())
    expect(screen.getByRole('button', { name: 'Sore' })).toHaveAttribute('aria-pressed', 'true')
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
    mockFetch({ 'GET /api/weeks/2026-12-07/sessions': () => json(200, week) })

    // when
    render(<WeekPanel today="2026-12-09" />)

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
    const fetchMock = mockFetch({ 'GET /api/weeks/2026-12-07/sessions': () => json(200, week) })

    // when
    render(<WeekPanel today="2026-12-13" />)

    // then
    await screen.findByText('Load week · 3.6 h planned of 10.5 h')
    expect(fetchMock.mock.calls.map((call) => call[0])).toEqual(['/api/weeks/2026-12-07/sessions'])
  })

  it('says when the coach has not written the week yet', async () => {
    // given
    mockFetch({
      'GET /api/weeks/2026-12-14/sessions': () =>
        json(200, { ...week, weekStart: '2026-12-14', plannedHours: { swim: 0, bike: 0, run: 0, strength: 0, total: 0 }, sessions: [], findings: [] }),
    })

    // when
    render(<WeekPanel today="2026-12-14" />)

    // then
    expect(await screen.findByText('No plan for this week yet. The coach writes it.')).toBeInTheDocument()
  })

  it('offers a retry when the week cannot be loaded', async () => {
    // given
    mockFetch({ 'GET /api/weeks/2026-12-07/sessions': () => json(500) })

    // when
    render(<WeekPanel today="2026-12-09" />)

    // then
    expect(await screen.findByRole('alert')).toHaveTextContent('The server answered 500.')
    expect(screen.getByRole('button', { name: 'Try again' })).toBeInTheDocument()
  })
})

describe('Fitness', () => {
  it('draws both charts from the fitness data', () => {
    // when
    render(<FitnessCharts fitness={fitness as never} />)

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
    render(<GatesPanel />)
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
    render(<GatesPanel />)

    // then
    expect(await screen.findByRole('button', { name: 'I did T1' })).toBeInTheDocument()
  })

  it('shows the go / no-go and this week’s breach', async () => {
    // given
    mockFetch({ 'GET /api/gates': () => json(200, gates) })

    // when
    render(<GatesPanel />)

    // then
    expect(await screen.findByText('Go / no-go: Not decided yet')).toBeInTheDocument()
    expect(screen.getByText(/averaged HR 146 with no ride before it/)).toBeInTheDocument()
  })
})

describe('Dashboard', () => {
  it('shows all six sections on one page', async () => {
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

  it('shows the login on 401, then the dashboard after a good password', async () => {
    // given
    let isLoggedIn = false
    mockFetch({
      ...Object.fromEntries(
        Object.entries(dashboardRoutes).map(([route, answer]) => [route, () => (isLoggedIn ? answer() : json(401, { message: 'Not logged in.' }))]),
      ),
      'POST /api/login': ({ init }) => {
        isLoggedIn = JSON.parse(String(init.body)).password === 'secret'
        return isLoggedIn ? json(204) : json(401, { message: 'Wrong password.' })
      },
    })
    render(<App />)
    await userEvent.type(await screen.findByLabelText('Password'), 'secret')

    // when
    await userEvent.click(screen.getByRole('button', { name: 'Log in' }))

    // then
    expect(await screen.findByText('Easy')).toBeInTheDocument()
    expect(screen.getByRole('heading', { name: 'Multisport' })).toBeInTheDocument()
  })

  it('shows the server message for a wrong password', async () => {
    // given
    mockFetch({
      'GET /api/today': () => json(401, { message: 'Not logged in.' }),
      'GET /api/season': () => json(401, { message: 'Not logged in.' }),
      'GET /api/fitness': () => json(401, { message: 'Not logged in.' }),
      'GET /api/gates': () => json(401, { message: 'Not logged in.' }),
      [`GET /api/weeks/${mondayOf(toIsoDate(new Date()))}/sessions`]: () => json(401, { message: 'Not logged in.' }),
      'POST /api/login': () => json(401, { message: 'Wrong password.' }),
    })
    render(<App />)
    await userEvent.type(await screen.findByLabelText('Password'), 'nope')

    // when
    await userEvent.click(screen.getByRole('button', { name: 'Log in' }))

    // then
    expect(await screen.findByRole('alert')).toHaveTextContent('Wrong password.')
  })
})
