import { vi } from 'vitest'

type Handler = (request: { url: string; init: RequestInit }) => { status: number; body?: unknown }

export function json(status: number, body?: unknown) {
  return { status, body }
}

// Routes match on method + path ("GET /api/today"); the query string is checked inside the handler.
export function mockFetch(routes: Record<string, Handler>) {
  const fetchMock = vi.fn(async (url: string, init: RequestInit = {}) => {
    const path = url.split('?')[0]
    const handler = routes[`${init.method ?? 'GET'} ${path}`]
    if (!handler) throw new Error(`No mock for ${init.method ?? 'GET'} ${url}`)
    const { status, body } = handler({ url, init })
    return new Response(body === undefined ? null : JSON.stringify(body), {
      status,
      headers: { 'Content-Type': 'application/json' },
    })
  })
  vi.stubGlobal('fetch', fetchMock)
  return fetchMock
}
