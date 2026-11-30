import { fireEvent, render, screen } from '@testing-library/react'
import userEvent from '@testing-library/user-event'
import { useState } from 'react'
import { describe, expect, it, vi } from 'vitest'
import { Modal } from './Modal'

describe('Modal', () => {
  it('is hidden when closed and shown with an accessible title when open', () => {
    const { rerender } = render(
      <Modal open={false} onClose={() => {}} title="Usuń konto">
        Treść
      </Modal>,
    )
    expect(screen.queryByRole('dialog')).toBeNull()
    rerender(
      <Modal open onClose={() => {}} title="Usuń konto">
        Treść
      </Modal>,
    )
    expect(screen.getByRole('dialog', { name: 'Usuń konto' })).toHaveTextContent('Treść')
  })

  it('calls onClose on Esc (cancel event)', () => {
    const onClose = vi.fn()
    render(
      <Modal open onClose={onClose} title="Tytuł">
        x
      </Modal>,
    )
    const cancel = new Event('cancel', { cancelable: true })
    fireEvent(screen.getByRole('dialog'), cancel)
    expect(cancel.defaultPrevented).toBe(true)
    expect(onClose).toHaveBeenCalledOnce()
  })

  it('closes via the close button and the backdrop', async () => {
    function Host() {
      const [open, setOpen] = useState(true)
      return (
        <>
          <button onClick={() => setOpen(true)}>Otwórz</button>
          <Modal open={open} onClose={() => setOpen(false)} title="Tytuł">
            x
          </Modal>
        </>
      )
    }
    render(<Host />)
    await userEvent.click(screen.getByRole('button', { name: 'Zamknij' }))
    expect(screen.queryByRole('dialog')).toBeNull()

    await userEvent.click(screen.getByRole('button', { name: 'Otwórz' }))
    expect(screen.getByRole('dialog')).toBeInTheDocument()
    await userEvent.click(screen.getByRole('dialog'))
    expect(screen.queryByRole('dialog')).toBeNull()
  })
})
