/**
 * Stand-in for `html5-qrcode` – the real library needs a camera and canvas, which jsdom does not have.
 *
 * Usage (the factory must be inline for `vi.mock` hoisting):
 *
 *   vi.mock('html5-qrcode', () => import('../../test/mockHtml5Qrcode'))
 *
 * `start` resolves (camera granted) unless a test makes it reject; `emitDecode('SC-0203')` simulates the camera
 * recognising a code. Call `resetQrMock()` in `beforeEach`.
 */
import { vi } from 'vitest'

export const qrMock = {
  start: vi.fn<(...args: unknown[]) => Promise<null>>(),
  stop: vi.fn<() => Promise<void>>(),
  clear: vi.fn<() => void>(),
}

export function resetQrMock() {
  qrMock.start.mockReset().mockResolvedValue(null)
  qrMock.stop.mockReset().mockResolvedValue(undefined)
  qrMock.clear.mockReset()
}

resetQrMock()

/** Simulates a recognised code: calls the success callback the component passed to the last `start`. */
export function emitDecode(text: string) {
  const onSuccess = qrMock.start.mock.calls.at(-1)?.[2] as ((decoded: string) => void) | undefined
  if (!onSuccess) throw new Error('html5-qrcode is not running – no success callback to call')
  onSuccess(text)
}

export class Html5Qrcode {
  readonly elementId: string
  isScanning = false

  constructor(elementId: string) {
    this.elementId = elementId
  }

  start(...args: unknown[]) {
    return qrMock.start(...args)
  }

  stop() {
    return qrMock.stop()
  }

  clear() {
    return qrMock.clear()
  }
}
