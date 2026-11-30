import { QueryClient, QueryClientProvider } from '@tanstack/react-query'
import { render } from '@testing-library/react'
import type { ReactNode } from 'react'
import { RouterProvider, createMemoryRouter } from 'react-router-dom'
import type { RouteObject } from 'react-router-dom'
import { routes as appRoutes } from '../routes'

type Options = {
  /** Initial URL, e.g. `/app/portfel?x=1`. */
  route?: string
  /** Route pattern `ui` is mounted at (for components reading `useParams`). */
  path?: string
}

function renderRoutes(routes: RouteObject[], route: string) {
  const queryClient = new QueryClient({ defaultOptions: { queries: { retry: false } } })
  const router = createMemoryRouter(routes, { initialEntries: [route] })
  return {
    router,
    queryClient,
    ...render(
      <QueryClientProvider client={queryClient}>
        <RouterProvider router={router} />
      </QueryClientProvider>,
    ),
  }
}

/** Render `ui` inside a fresh QueryClient (no retries) and a memory data router. */
export function renderWithProviders(ui: ReactNode, { route = '/', path = '*' }: Options = {}) {
  return renderRoutes([{ path, element: ui }], route)
}

/** Render the real app route tree at `route`. */
export function renderApp(route = '/') {
  return renderRoutes(appRoutes, route)
}
