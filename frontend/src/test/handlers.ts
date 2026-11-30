import type { RequestHandler } from 'msw'

/** Default MSW handlers shared by all tests. Empty on purpose: add per-test handlers with `server.use(...)`. */
export const handlers: RequestHandler[] = []
