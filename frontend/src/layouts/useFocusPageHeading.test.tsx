import { act, render, screen, waitFor } from '@testing-library/react'
import { useEffect, useState } from 'react'
import { Outlet, RouterProvider, createMemoryRouter } from 'react-router-dom'
import { describe, expect, it } from 'vitest'
import { useFocusPageHeading } from './useFocusPageHeading'

function Layout() {
  const mainRef = useFocusPageHeading<HTMLElement>()
  return (
    <main ref={mainRef}>
      <Outlet />
    </main>
  )
}

/** Like a lazy page: the heading only appears after the first render. */
function LatePage() {
  const [ready, setReady] = useState(false)
  useEffect(() => {
    const timer = setTimeout(() => setReady(true), 20)
    return () => clearTimeout(timer)
  }, [])
  return ready ? <h1>Późna strona</h1> : <p>Ładowanie…</p>
}

function renderLayout() {
  const router = createMemoryRouter(
    [
      {
        path: '/',
        element: <Layout />,
        children: [
          { index: true, element: <h1>Start</h1> },
          { path: 'a', element: <h1>Strona A</h1> },
          { path: 'late', element: <LatePage /> },
        ],
      },
    ],
    { initialEntries: ['/'] },
  )
  render(<RouterProvider router={router} />)
  return router
}

describe('useFocusPageHeading', () => {
  it('leaves focus alone on the first render', async () => {
    renderLayout()
    await screen.findByRole('heading', { level: 1, name: 'Start' })
    expect(document.body).toHaveFocus()
  })

  it('moves focus to the new page h1 after a route change', async () => {
    const router = renderLayout()
    await screen.findByRole('heading', { level: 1, name: 'Start' })

    await act(async () => {
      await router.navigate('/a')
    })

    expect(screen.getByRole('heading', { level: 1, name: 'Strona A' })).toHaveFocus()
  })

  it('waits for a lazily rendered h1 before focusing it', async () => {
    const router = renderLayout()
    await screen.findByRole('heading', { level: 1, name: 'Start' })

    await act(async () => {
      await router.navigate('/late')
    })
    expect(screen.getByText('Ładowanie…')).toBeInTheDocument()

    await waitFor(() =>
      expect(screen.getByRole('heading', { level: 1, name: 'Późna strona' })).toHaveFocus(),
    )
  })
})
