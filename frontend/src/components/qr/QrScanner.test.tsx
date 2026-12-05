import { render, screen, waitFor } from '@testing-library/react'
import { beforeEach, describe, expect, it, vi } from 'vitest'
import { emitDecode, qrMock, resetQrMock } from '../../test/mockHtml5Qrcode'
import { cameraErrorMessage, QrScanner } from './QrScanner'

vi.mock('html5-qrcode', () => import('../../test/mockHtml5Qrcode'))

beforeEach(() => resetQrMock())

const named = (name: string, message = name) => Object.assign(new Error(message), { name })

describe('QrScanner', () => {
  it('starts the rear camera and reports every decoded code', async () => {
    const onDecode = vi.fn()
    render(<QrScanner onDecode={onDecode} />)

    await waitFor(() => expect(qrMock.start).toHaveBeenCalledTimes(1))
    expect(qrMock.start.mock.calls[0]?.[0]).toEqual({ facingMode: 'environment' })

    emitDecode('SC-0203')
    expect(onDecode).toHaveBeenCalledWith('SC-0203')
    expect(screen.queryByRole('alert')).not.toBeInTheDocument()
  })

  it('explains a denied camera permission and points to the manual entry', async () => {
    qrMock.start.mockRejectedValueOnce(named('NotAllowedError', 'Permission denied by user'))
    render(<QrScanner onDecode={vi.fn()} />)

    expect(await screen.findByRole('alert')).toHaveTextContent(
      'Brak dostępu do aparatu. Zezwól na użycie kamery w ustawieniach przeglądarki albo wpisz ID ręcznie.',
    )
  })

  it('explains a device without any camera', async () => {
    qrMock.start.mockRejectedValueOnce(named('NotFoundError', 'Requested device not found'))
    render(<QrScanner onDecode={vi.fn()} />)

    expect(await screen.findByRole('alert')).toHaveTextContent(
      'Nie znaleziono kamery w tym urządzeniu. Wpisz ID ręcznie.',
    )
  })

  it('does not start the camera while inactive', () => {
    render(<QrScanner onDecode={vi.fn()} active={false} />)

    expect(screen.getByText('Aparat wstrzymany')).toBeInTheDocument()
    expect(qrMock.start).not.toHaveBeenCalled()
  })

  it('releases the camera when it is switched off', async () => {
    const { rerender } = render(<QrScanner onDecode={vi.fn()} />)
    await waitFor(() => expect(qrMock.start).toHaveBeenCalled())

    rerender(<QrScanner onDecode={vi.fn()} active={false} />)

    await waitFor(() => expect(qrMock.stop).toHaveBeenCalled())
    expect(qrMock.clear).toHaveBeenCalled()
  })

  it('releases a camera that finishes starting after the component is gone', async () => {
    let finishStart: (value: null) => void = () => undefined
    qrMock.start.mockImplementationOnce(
      () => new Promise<null>((resolve) => (finishStart = resolve)),
    )
    const { unmount } = render(<QrScanner onDecode={vi.fn()} />)
    await waitFor(() => expect(qrMock.start).toHaveBeenCalled())

    unmount()
    qrMock.stop.mockClear()
    finishStart(null)

    await waitFor(() => expect(qrMock.stop).toHaveBeenCalled())
  })

  it('ignores codes that arrive after the component is gone', async () => {
    const onDecode = vi.fn()
    const { unmount } = render(<QrScanner onDecode={onDecode} />)
    await waitFor(() => expect(qrMock.start).toHaveBeenCalled())
    const onSuccess = qrMock.start.mock.calls[0]?.[2] as (text: string) => void

    unmount()
    onSuccess('SC-0203')

    expect(onDecode).not.toHaveBeenCalled()
  })
})

describe('cameraErrorMessage', () => {
  it('falls back to a generic message for unknown failures', () => {
    expect(cameraErrorMessage('Camera streaming not supported by the browser.')).toBe(
      'Nie udało się uruchomić skanera. Wpisz ID ręcznie.',
    )
  })

  it('recognises a plain string naming the denied permission', () => {
    expect(cameraErrorMessage('Error getting userMedia, error = NotAllowedError')).toMatch(
      /^Brak dostępu do aparatu/,
    )
  })
})
