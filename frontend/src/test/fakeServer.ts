import { vi } from 'vitest'

/** One request the screen made, with its JSON body (if any). */
export type Call = { method: string; url: string; body: unknown }

type Answer = { status?: number; json?: unknown }

/**
 * Stands in for the server: answers fetch() from a table of "METHOD /path" → answer, and records
 * every call so a test can check what the screen sent. Unknown requests answer 404.
 */
export function fakeServer(routes: Record<string, Answer | ((call: Call) => Answer)>) {
  const calls: Call[] = []
  vi.stubGlobal('fetch', vi.fn(async (input: string, init?: RequestInit) => {
    const method = init?.method ?? 'GET'
    const url = String(input)
    const body = typeof init?.body === 'string' ? JSON.parse(init.body) : undefined
    const call = { method, url, body }
    calls.push(call)
    const route = routes[`${method} ${url}`]
    const answer = typeof route === 'function' ? route(call) : (route ?? { status: 404, json: { message: 'not found' } })
    return new Response(answer.json === undefined ? null : JSON.stringify(answer.json), {
      status: answer.status ?? 200,
      headers: { 'Content-Type': 'application/json' },
    })
  }))
  return calls
}
