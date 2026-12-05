import { describe, expect, it } from 'vitest'
import { MAX_POINTS, addPoint, openRing, polygonProblem, removeLastPoint } from './polygon'
import type { Point } from './polygon'

const triangle: Point[] = [
  [50.06, 19.93],
  [50.06, 19.94],
  [50.07, 19.935],
]

describe('addPoint', () => {
  it('appends a vertex, rounded to 6 decimal places', () => {
    expect(addPoint([], [50.0612345678, 19.9301234567])).toEqual([[50.061235, 19.930123]])
  })

  it('ignores a repeat of the last vertex (double click)', () => {
    const once = addPoint([], [50.06, 19.93])
    expect(addPoint(once, [50.06, 19.93])).toBe(once)
  })

  it('stops at the API limit', () => {
    const full = Array.from({ length: MAX_POINTS }, (_, i): Point => [50 + i * 1e-4, 19.9])
    expect(addPoint(full, [51, 20])).toBe(full)
  })

  it('returns a new array, leaving the previous one untouched', () => {
    const before = [...triangle]
    const after = addPoint(triangle, [50.08, 19.94])
    expect(after).toHaveLength(4)
    expect(triangle).toEqual(before)
  })
})

describe('removeLastPoint', () => {
  it('drops the last vertex and is safe on an empty list', () => {
    expect(removeLastPoint(triangle)).toEqual(triangle.slice(0, 2))
    expect(removeLastPoint([])).toEqual([])
  })
})

describe('openRing', () => {
  it('drops the closing repeat of the first point', () => {
    expect(openRing([...triangle, triangle[0]])).toEqual(triangle)
  })

  it('keeps an open ring as it is', () => {
    expect(openRing(triangle)).toEqual(triangle)
  })
})

describe('polygonProblem', () => {
  it('accepts a triangle with an area', () => {
    expect(polygonProblem(triangle)).toBeNull()
  })

  it('asks for at least three points', () => {
    expect(polygonProblem([])).toBe('Zaznacz na mapie co najmniej 3 punkty.')
    expect(polygonProblem(triangle.slice(0, 2))).toBe('Zaznacz na mapie co najmniej 3 punkty.')
  })

  it('refuses repeated points as a shape', () => {
    const same: Point[] = [triangle[0], triangle[0], triangle[1]]
    expect(polygonProblem(same)).toBe('Punkty muszą być różne.')
  })

  it('refuses points on one straight line (zero area)', () => {
    const line: Point[] = [
      [50.06, 19.93],
      [50.065, 19.935],
      [50.07, 19.94],
      [50.075, 19.945],
    ]
    expect(polygonProblem(line)).toBe('Punkty nie mogą leżeć na jednej linii.')
  })
})
