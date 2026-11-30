import { describe, expect, it } from 'vitest'
import { resolveRedirect } from './roles'

describe('resolveRedirect', () => {
  it.each([
    ['klient', null, '/app'],
    ['serwisant', null, '/serwis'],
    ['administrator', null, '/admin'],
    ['klient', '/app/portfel?x=1', '/app/portfel?x=1'],
    ['klient', '/admin/flota', '/app'],
    ['serwisant', '/app', '/serwis'],
    ['administrator', '/serwis/zadania', '/serwis/zadania'],
    ['serwisant', '/admin', '/serwis'],
    ['klient', '/cennik', '/cennik'],
    ['klient', '/logowanie', '/app'],
    ['klient', '//evil.example', '/app'],
    ['klient', 'https://evil.example', '/app'],
    ['klient', '/\\evil.example', '/app'],
    ['klient', '/application', '/application'],
  ] as const)('%s with next=%s → %s', (rola, next, expected) => {
    expect(resolveRedirect(rola, next)).toBe(expected)
  })
})
