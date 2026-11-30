import type { RequestHandler } from 'msw'
import { authHandlers } from './fixtures/auth'

/** Default MSW handlers shared by all tests (visitor is anonymous). Add per-test handlers with `server.use(...)`. */
export const handlers: RequestHandler[] = [...authHandlers]
