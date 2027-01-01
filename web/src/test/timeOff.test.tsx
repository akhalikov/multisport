import { render, screen, waitFor, within } from '@testing-library/react'
import userEvent from '@testing-library/user-event'
import { afterEach, beforeEach, describe, expect, it, vi } from 'vitest'
import type { TimeOff } from '../api'
import { App } from '../App'
import { LineChart } from '../LineChart'
import fitness from './fixtures/fitness.json'
import gates from './fixtures/gates.json'
import season from './fixtures/season.json'
import today from './fixtures/today.json'
import week from './fixtures/week.json'
import { json, mockFetch } from './mockFetch'

const sickness: TimeOff = { id: 7, type: 'SICKNESS', allowsTraining: false, firstDay: '2026-12-07', lastDay: null, note: 'Test note' }
const travel: TimeOff = { id: 5, type: 'TRAVEL', allowsTraining: true, firstDay: '2025-11-02', lastDay: '2025-11-06', note: null }

const routes = {
  'GET /api/athlete': () => json(200, { name: 'Test Athlete', streak: { weeks: 41, paused: false } }),
  'GET /api/today': () => json(200, today),
  'GET /api/season': () => json(200, season),
  'GET /api/fitness': () => json(200, fitness),
  'GET /api/gates': () => json(200, gates),
  'GET /api/garmin-sync': () => json(200, { enabled: false, running: false, lastSyncAt: null, lastFailure: null, lastSuccessAt: null }),
  'GET /api/weeks/2026-12-07/sessions': () => json(200, week),
  'GET /api/time-off': () => json(200, [travel]),
}

const sickRoutes = {
  ...routes,
  'GET /api/today': () =>
    json(200, {
      ...today,
      verdict: 'TIME_OFF',
      reasons: ['Time off: sickness since 2026-12-07.'],
      sessions: [{ ...today.sessions[0], call: 'OFF' }],
    }),
  'GET /api/time-off': () => json(200, [sickness, travel]),
}

function bodyOf(fetchMock: ReturnType<typeof mockFetch>, method: string) {
  const call = fetchMock.mock.calls.find(([, init]) => init?.method === method)!
  return { url: call[0], body: call[1]?.body ? JSON.parse(String(call[1].body)) : undefined }
}

beforeEach(() => {
  vi.useFakeTimers({ toFake: ['Date'], now: new Date(2026, 11, 9, 9, 0) })
  HTMLDialogElement.prototype.showModal = function (this: HTMLDialogElement) {
    this.open = true
  }
})

afterEach(() => {
  vi.useRealTimers()
  window.history.replaceState(null, '', '/')
})

describe('Time off', () => {
  it('shows a sick day as off, hides the body check and marks the days up to today', async () => {
    // given
    mockFetch(sickRoutes)

    // when
    render(<App />)

    // then
    expect(await screen.findByText('No training today.')).toBeInTheDocument()
    expect(await screen.findByRole('heading', { name: 'Sickness since 7 Dec' })).toBeInTheDocument()
    expect(await screen.findByText('Time off. The plan stays as the coach wrote it.')).toBeInTheDocument()
    expect(screen.queryByText('How do the legs feel?')).not.toBeInTheDocument()
    expect(screen.getByRole('listitem', { name: 'Mon 7 Dec' })).toHaveTextContent('Sickness')
    expect(screen.getByRole('listitem', { name: 'Wed 9 Dec' })).toHaveTextContent('TodaySicknessSwim 45 min')
    expect(screen.getByRole('listitem', { name: 'Thu 10 Dec' })).not.toHaveTextContent('Sickness')
  })

  it('ends the period yesterday with "I\'m back today", keeps the note and loads today again', async () => {
    // given
    const fetchMock = mockFetch({ ...sickRoutes, 'PUT /api/time-off/7': () => json(200, { ...sickness, lastDay: '2026-12-08' }) })
    render(<App />)

    // when
    await userEvent.click(await screen.findByRole('button', { name: "I'm back today" }))

    // then
    expect(bodyOf(fetchMock, 'PUT').body).toEqual({ type: 'SICKNESS', firstDay: '2026-12-07', lastDay: '2026-12-08', note: 'Test note' })
    await waitFor(() => expect(fetchMock.mock.calls.filter(([url]) => url === '/api/today')).toHaveLength(2))
    expect(fetchMock.mock.calls.filter(([url]) => url === '/api/time-off')).toHaveLength(2)
  })

  it('has no "I\'m back today" on the first day', async () => {
    // given
    mockFetch({ ...sickRoutes, 'GET /api/time-off': () => json(200, [{ ...sickness, firstDay: '2026-12-09' }]) })

    // when
    render(<App />)

    // then
    await screen.findByRole('heading', { name: 'Sickness since 9 Dec' })
    expect(screen.queryByRole('button', { name: "I'm back today" })).not.toBeInTheDocument()
  })

  it('adds a period from today without a last day, then closes the form', async () => {
    // given
    const fetchMock = mockFetch({ ...routes, 'POST /api/time-off': () => json(201, sickness) })
    render(<App />)
    await screen.findByText('How do the legs feel?')

    // when
    await userEvent.click(screen.getByRole('button', { name: 'Add time off' }))
    await userEvent.click(screen.getByRole('button', { name: 'Family' }))
    await userEvent.type(screen.getByLabelText('Note (optional)'), '  Party ')
    await userEvent.click(screen.getByRole('button', { name: 'Save' }))

    // then
    expect(bodyOf(fetchMock, 'POST').body).toEqual({ type: 'FAMILY', firstDay: '2026-12-09', lastDay: null, note: 'Party' })
    await waitFor(() => expect(screen.queryByRole('dialog')).not.toBeInTheDocument())
  })

  it('keeps the form open and says why the server refuses a period', async () => {
    // given
    const message = 'These days overlap with another sickness period that starts on 2026-12-07.'
    mockFetch({ ...routes, 'POST /api/time-off': () => json(409, { message }) })
    render(<App />)
    await screen.findByText('How do the legs feel?')
    await userEvent.click(screen.getByRole('button', { name: 'Add time off' }))

    // when
    await userEvent.click(screen.getByRole('button', { name: 'Save' }))

    // then
    expect(await within(screen.getByRole('dialog')).findByRole('alert')).toHaveTextContent(message)
  })

  it('edits a period from the list', async () => {
    // given
    const fetchMock = mockFetch({ ...routes, 'PUT /api/time-off/5': () => json(200, travel) })
    window.location.hash = '#time-off'
    render(<App />)
    const row = (await screen.findByText('2 Nov 2025 to 6 Nov 2025')).closest('li')!
    expect(row).toHaveTextContent('5 days')

    // when
    await userEvent.click(within(row).getByRole('button', { name: 'Edit' }))
    await userEvent.clear(screen.getByLabelText('Last day'))
    await userEvent.type(screen.getByLabelText('Last day'), '2025-11-08')
    await userEvent.click(screen.getByRole('button', { name: 'Save' }))

    // then
    expect(bodyOf(fetchMock, 'PUT')).toEqual({
      url: '/api/time-off/5',
      body: { type: 'TRAVEL', firstDay: '2025-11-02', lastDay: '2025-11-08', note: null },
    })
  })

  it('deletes a period only after asking', async () => {
    // given
    const fetchMock = mockFetch({ ...routes, 'DELETE /api/time-off/5': () => json(204) })
    window.location.hash = '#time-off'
    render(<App />)
    await userEvent.click(await screen.findByRole('button', { name: 'Delete' }))
    expect(fetchMock.mock.calls.filter(([, init]) => init?.method === 'DELETE')).toHaveLength(0)

    // when
    await userEvent.click(screen.getByRole('button', { name: 'Yes, delete it' }))

    // then
    expect(bodyOf(fetchMock, 'DELETE').url).toBe('/api/time-off/5')
  })

  it('shades the days in the chart and names the type with the daily value', async () => {
    // given
    const dates = ['2026-12-05', '2026-12-06', '2026-12-07', '2026-12-08', '2026-12-09']
    render(
      <LineChart title="Test chart" dates={dates} series={[{ label: 'Form', color: 'blue', values: [1, 2, 3, 4, 5] }]} timeOff={[sickness, travel]} />,
    )

    // when
    screen.getByRole('img', { name: /Test chart/ }).focus()
    await userEvent.keyboard('{ArrowLeft}')

    // then
    expect(document.querySelectorAll('.chart .time-off')).toHaveLength(1)
    expect(screen.getByText('8 Dec · Sickness')).toBeInTheDocument()
  })
})
