import { File as NodeFile } from 'node:buffer'

/**
 * A `File` that Node's `fetch` can serialise. jsdom's own `File` makes undici fail multipart uploads with
 * "Request body length does not match content-length header", so tests that upload use this one.
 */
export const uploadFile = (name: string, type: string, size = 4): File =>
  new NodeFile([new Uint8Array(size)], name, { type }) as unknown as File
