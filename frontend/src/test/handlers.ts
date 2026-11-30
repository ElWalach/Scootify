import type { RequestHandler } from 'msw'
import { authHandlers } from './fixtures/auth'
import { catalogHandlers } from './fixtures/catalog'
import { ridesHandlers } from './fixtures/rides'

/** Default MSW handlers shared by all tests (visitor is anonymous, catalog and rides are the happy path). Add per-test handlers with `server.use(...)`. */
export const handlers: RequestHandler[] = [...authHandlers, ...catalogHandlers, ...ridesHandlers]
