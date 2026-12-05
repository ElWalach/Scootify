/**
 * Pure drawing logic for zone polygons (no Leaflet here). Rules mirror `/api/admin/zones` (docs/api.md): at least 3
 * different points and a non-zero area; the API accepts up to 200 points, so drawing stops there.
 */

/** `[lat, lng]`, the order the API uses. */
export type Point = [lat: number, lng: number]

export const MIN_POINTS = 3
export const MAX_POINTS = 200

/** 6 decimal places ≈ 0.1 m: enough for a street-level zone, and keeps the stored numbers short. */
const round = (value: number) => Math.round(value * 1e6) / 1e6

/** Appends a vertex (rounded). A repeat of the last vertex or a full polygon leaves the list unchanged. */
export function addPoint(points: Point[], [lat, lng]: Point): Point[] {
  if (points.length >= MAX_POINTS) return points
  const next: Point = [round(lat), round(lng)]
  const last = points.at(-1)
  if (last && last[0] === next[0] && last[1] === next[1]) return points
  return [...points, next]
}

/** Drops the last vertex ("Cofnij punkt"). */
export function removeLastPoint(points: Point[]): Point[] {
  return points.slice(0, -1)
}

/** A stored ring may repeat its first point at the end (allowed by the API): drawing works on the open ring. */
export function openRing(ring: Point[]): Point[] {
  const first = ring[0]
  const last = ring.at(-1)
  const closed = ring.length > MIN_POINTS && first !== undefined && last !== undefined
  if (closed && first[0] === last[0] && first[1] === last[1]) return ring.slice(0, -1)
  return [...ring]
}

/** Twice the signed area (shoelace), measured from the first point to keep the numbers small. */
function twiceArea(points: Point[]): number {
  const [lat0, lng0] = points[0]
  let sum = 0
  for (let i = 1; i < points.length - 1; i++) {
    const ax = points[i][1] - lng0
    const ay = points[i][0] - lat0
    const bx = points[i + 1][1] - lng0
    const by = points[i + 1][0] - lat0
    sum += ax * by - bx * ay
  }
  return sum
}

/** Why the polygon cannot be saved, in Polish, or `null` when it can. */
export function polygonProblem(points: Point[]): string | null {
  if (points.length < MIN_POINTS) {
    return `Zaznacz na mapie co najmniej ${MIN_POINTS} punkty.`
  }
  if (new Set(points.map(([lat, lng]) => `${lat},${lng}`)).size < MIN_POINTS) {
    return 'Punkty muszą być różne.'
  }
  if (Math.abs(twiceArea(points)) < 1e-15) {
    return 'Punkty nie mogą leżeć na jednej linii.'
  }
  return null
}
