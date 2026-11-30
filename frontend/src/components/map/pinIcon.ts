import L from 'leaflet'
import { createElement } from 'react'
import { renderToStaticMarkup } from 'react-dom/server'
import { PinGlyph } from './PinGlyph'
import type { PinVariant } from './types'

/** Hit area of a marker; the selected state grows the glyph to 44px inside it. */
export const PIN_BOX = 44

/** Markup for a pin's `divIcon` – exported separately so it can be unit-tested without Leaflet's DOM. */
export function pinHtml(variant: PinVariant, label: string): string {
  return renderToStaticMarkup(createElement(PinGlyph, { variant, label }))
}

export function createPinIcon(variant: PinVariant, label: string): L.DivIcon {
  return L.divIcon({
    className: 'scootify-pin',
    html: pinHtml(variant, label),
    iconSize: [PIN_BOX, PIN_BOX],
    iconAnchor: [PIN_BOX / 2, PIN_BOX / 2],
  })
}
