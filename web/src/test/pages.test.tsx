import { render, screen, waitFor, within } from '@testing-library/react'
import userEvent from '@testing-library/user-event'
import { afterEach, beforeEach, describe, expect, it, vi } from 'vitest'
import type { TimeOff } from '../api'
import { App } from '../App'
import fitness from './fixtures/fitness.json'
import gates from './fixtures/gates.json'
import season from './fixtures/season.json'
import today from './fixtures/today.json'
import week from './fixtures/week.json'
import { json, mockFetch } from './mockFetch'

const routes = {
  'GET /api/athlete': () => json(200, { name: 'Test Athlete', streak: { weeks: 41, paused: false } }),
  'GET /api/today': () => json(200, today),
  'GET /api/season': () => json(200, { ...season, weeks: season.weeks.slice(1) }),
  'GET /api/fitness': () => json(200, fitness),
  'GET /api/gates': () => json(200, gates),
  'GET /api/garmin-sync': () => json(200, { enabled: true, running: false, lastSyncAt: null, lastFailure: null, lastSuccessAt: null }),
  'GET /api/weeks/2026-12-07/sessions': () => json(200, week),
  'GET /api/time-off': () => json(200, []),
}

function withTimeOff(period: Pick<TimeOff, 'type' | 'allowsTraining' | 'firstDay' | 'lastDay'>) {
  return { ...routes, 'GET /api/time-off': () => json(200, [{ id: 1, note: null, ...period }]) }
}

beforeEach(() => {
  vi.useFakeTimers({ toFake: ['Date'], now: new Date(2026, 11, 9, 9, 0) })
})

afterEach(() => {
  vi.useRealTimers()
  window.history.replaceState(null, '', '/')
})

describe('Menu', () => {
  it('opens each page from its link and marks it', async () => {
    // given
    mockFetch(routes)
    render(<App />)

    for (const [link, content] of [
      ['Plan', /weeks to the Tatra Loop/],
      ['Fitness', 'Past weeks: easy and hard training'],
      ['Goals', 'Checkpoints on the way to the 70.3'],
      ['Time off', 'Time off'],
      ['Today', 'Readiness'],
    ] as const) {
      // when
      await userEvent.click(screen.getByRole('link', { name: link }))

      // then
      expect(await screen.findByRole('heading', { level: 1, name: link })).toBeInTheDocument()
      expect(await screen.findByRole('heading', { name: content })).toBeInTheDocument()
      expect(screen.getByRole('link', { name: link })).toHaveAttribute('aria-current', 'page')
    }
  })

  it('opens Today from the logo', async () => {
    // given
    window.history.replaceState(null, '', '/#goals')
    mockFetch(routes)
    render(<App />)

    // when
    await userEvent.click(screen.getByRole('link', { name: 'Multisport, go to Today' }))

    // then
    expect(await screen.findByRole('heading', { level: 1, name: 'Today' })).toBeInTheDocument()
  })

  it('goes back to the page before with the browser', async () => {
    // given
    mockFetch(routes)
    render(<App />)
    await userEvent.click(screen.getByRole('link', { name: 'Goals' }))
    await screen.findByRole('heading', { level: 1, name: 'Goals' })

    // when
    window.history.back()

    // then
    expect(await screen.findByRole('heading', { level: 1, name: 'Today' })).toBeInTheDocument()
  })

  it('opens Today for an unknown address', () => {
    // given
    mockFetch(routes)
    window.location.hash = '#made-up'

    // when
    render(<App />)

    // then
    expect(screen.getByRole('heading', { level: 1, name: 'Today' })).toBeInTheDocument()
  })

  it.each([
    [{ weeks: 41, paused: false }, 'Training streak: 41 weeks'],
    [{ weeks: 1, paused: false }, 'Training streak: 1 week'],
    [{ weeks: 41, paused: true }, 'Training streak: 41 paused'],
  ])('shows the name and the streak %j', async (streak, text) => {
    // given
    mockFetch({ ...routes, 'GET /api/athlete': () => json(200, { name: 'Test Athlete', streak }) })

    // when
    render(<App />)

    // then
    const name = await screen.findByText('Test Athlete')
    expect(name.closest('.menu-header')).toHaveTextContent(text)
  })

  it('remembers that it is collapsed', async () => {
    // given
    mockFetch(routes)
    const { unmount } = render(<App />)

    // when
    await userEvent.click(screen.getByRole('button', { name: 'Collapse the menu' }))
    unmount()
    render(<App />)

    // then
    expect(screen.getByRole('button', { name: 'Open the menu' })).toHaveAttribute('aria-expanded', 'false')
    expect(screen.getByRole('link', { name: 'Plan' })).toBeInTheDocument()
  })

  it('starts collapsed in a narrow window', () => {
    // given
    mockFetch(routes)
    vi.stubGlobal('innerWidth', 900)

    // when
    render(<App />)

    // then
    expect(screen.getByRole('button', { name: 'Open the menu' })).toBeInTheDocument()
  })

  it('marks the sync button after a failed sync', async () => {
    // given
    mockFetch({
      ...routes,
      'GET /api/garmin-sync': () =>
        json(200, { enabled: true, running: false, lastSyncAt: '2026-12-09T06:30:00Z', lastFailure: 'UNEXPECTED', lastSuccessAt: null }),
    })

    // when
    render(<App />)

    // then
    const syncButton = await screen.findByRole('button', { name: 'Sync now' })
    expect(syncButton).toHaveAttribute('data-tip', 'Garmin sync failed. Open the menu to see why.')
    expect(syncButton.querySelector('.menu-mark')).toBeInTheDocument()
  })
})

describe('Plan', () => {
  beforeEach(() => {
    window.location.hash = '#plan'
  })

  it('counts down to the next big goal and puts each open checkpoint in its phase', async () => {
    // given
    mockFetch({
      ...routes,
      'GET /api/gates': () => json(200, { ...gates, gates: gates.gates.map((gate) => (gate.key === 'S2' ? { ...gate, state: 'PASSED' } : gate)) }),
    })

    // when
    render(<App />)

    // then
    const road = (await screen.findByRole('heading', { name: '33 weeks to the Tatra Loop' })).closest('section')!
    const phases = within(road).getAllByRole('listitem')
    expect(phases.map((phase) => within(phase).getByRole('heading').textContent)).toEqual([
      'Winter build',
      'Outdoor build',
      'Tatra-specific',
      'Taper',
    ])
    await waitFor(() => expect(phases[0]).toHaveTextContent('Checkpoint, Feb 2027 to Mar 2027: Swim 400 m of crawl without a stop'))
    expect(phases[0]).toHaveTextContent('Now, until 28 Feb')
    expect(phases[3]).toHaveTextContent('19 to 31 JulTrain less, so you arrive fresh.31 Jul: Tatra Loop')
    expect(road).not.toHaveTextContent('Swim 1,000 m')
    expect(road).not.toHaveTextContent('sprint triathlon')
  })

  it('counts down to the 70.3 after the Tatra Loop', async () => {
    // given
    vi.setSystemTime(new Date(2027, 7, 2, 9, 0))
    mockFetch({
      ...routes,
      'GET /api/weeks/2027-08-02/sessions': () => json(200, week),
      'GET /api/season': () => json(200, { ...season, weeks: season.weeks.filter(({ weekStart }) => weekStart >= '2027-08-02') }),
    })

    // when
    render(<App />)

    // then
    expect(await screen.findByRole('heading', { name: '50 weeks to the IRONMAN 70.3' })).toBeInTheDocument()
    expect(screen.getByText(/The race is not chosen yet/)).toBeInTheDocument()
  })

  it('shows five weeks in plain words, then all of them with the races', async () => {
    // given
    mockFetch(routes)
    render(<App />)
    const nextWeeks = (await screen.findByRole('heading', { name: 'This week and the next four' })).closest('section')!
    const rows = document.getElementsByClassName('week-date')
    expect(rows).toHaveLength(5)
    expect(rows[0]).toHaveTextContent('This week')
    expect(rows[1].parentElement).toHaveTextContent('14 to 20 DecEasier week')
    expect(nextWeeks).toHaveTextContent('Swim 1.5 h')
    expect(screen.queryByRole('note')).not.toBeInTheDocument()

    // when
    await userEvent.click(screen.getByRole('button', { name: 'Show all weeks' }))

    // then
    expect(rows).toHaveLength(season.weeks.length - 1)
    expect(screen.getByText('Race week: Tatra Loop')).toBeInTheDocument()
    expect(screen.queryByText(/Gate S1/)).not.toBeInTheDocument()
  })

  it.each([
    ['a day off', { type: 'SICKNESS', allowsTraining: false, firstDay: '2026-12-09', lastDay: null }, 'You are on time off: sickness, since 9 Dec'],
    ['day seven after three days off', { type: 'FAMILY', allowsTraining: false, firstDay: '2026-11-30', lastDay: '2026-12-02' }, 'You are just back from time off'],
  ] as const)('says that the hours are not advice on %s', async (_, period, message) => {
    // given
    mockFetch(withTimeOff(period))

    // when
    render(<App />)

    // then
    const note = await screen.findByRole('note')
    expect(note).toHaveTextContent(message)
    expect(note).toHaveTextContent('Do not use them as advice.')
    expect(screen.getAllByText('old plan')).toHaveLength(5)
  })

  it.each([
    ['travel', { type: 'TRAVEL', allowsTraining: true, firstDay: '2026-12-01', lastDay: null }],
    ['two days off', { type: 'FAMILY', allowsTraining: false, firstDay: '2026-12-07', lastDay: '2026-12-08' }],
    ['day eight after a break', { type: 'FAMILY', allowsTraining: false, firstDay: '2026-11-25', lastDay: '2026-12-01' }],
  ] as const)('keeps the hours as the plan for %s', async (_, period) => {
    // given
    const fetchMock = mockFetch(withTimeOff(period))

    // when
    render(<App />)

    // then
    await screen.findByText(/After three full weeks comes an easier one/)
    await waitFor(() => expect(fetchMock.mock.results.length).toBe(7))
    expect(screen.queryByRole('note')).not.toBeInTheDocument()
  })
})

describe('Goals', () => {
  it('counts down to each goal and says when the race is not chosen', async () => {
    // given
    mockFetch(routes)
    window.location.hash = '#goals'

    // when
    render(<App />)

    // then
    const tatra = (await screen.findByRole('heading', { name: 'Tatra Loop' })).closest('li')!
    expect(tatra).toHaveTextContent('33 weeksSaturday 31 July 2027')
    const sprint = screen.getByRole('heading', { name: 'Sprint triathlon' }).closest('li')!
    expect(sprint).toHaveTextContent('about 36 weeksAugust 2027, race not chosen yet')
  })
})

describe('Fitness', () => {
  it('shows the load figures', async () => {
    // given
    mockFetch(routes)
    window.location.hash = '#fitness'

    // when
    render(<App />)

    // then
    expect(await screen.findByText('1.32×')).toBeInTheDocument()
  })
})
