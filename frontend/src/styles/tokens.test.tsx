import { render, screen } from '@testing-library/react'
import { readFile } from 'node:fs/promises'
import { createRequire } from 'node:module'
import { dirname, resolve } from 'node:path'
import { fileURLToPath } from 'node:url'
import { compile } from 'tailwindcss'
import { beforeAll, describe, expect, it } from 'vitest'

// Every color token from docs/design/tokens.md. Keep in sync with the @theme block in index.css.
const COLOR_TOKENS: Record<string, string> = {
  brand: '#4b0f1f',
  'brand-2': '#6e1a30',
  accent: '#f9a27b',
  ink: '#1f1f1f',
  surface: '#f4f3f2',
  line: '#e0e0e0',
  white: '#ffffff',
  map: '#ece9e4',
  muted: '#666666',
  'success-bg': '#e3f3e6',
  'success-fg': '#2a7549',
  'danger-bg': '#fce8e6',
  'danger-fg': '#c0392b',
  'info-bg': '#e5edfb',
  'info-fg': '#2f5da8',
  'warning-bg': '#ffe3d3',
  'warning-fg': '#a64d25',
}

const require = createRequire(import.meta.url)
const stylesDir = dirname(fileURLToPath(import.meta.url))
const srcDir = resolve(stylesDir, '..')

// Tailwind's compiler resolves `@import 'tailwindcss'` itself, so hand it the package files from disk.
async function loadStylesheet(id: string, base: string) {
  const path =
    id === 'tailwindcss'
      ? require.resolve('tailwindcss/index.css')
      : resolve(base, id.endsWith('.css') ? id : `${id}.css`)
  return { content: await readFile(path, 'utf8'), base: dirname(path), path }
}

let builtCss = ''

beforeAll(async () => {
  const indexCss = await readFile(resolve(srcDir, 'index.css'), 'utf8')
  const compiler = await compile(indexCss, {
    base: srcDir,
    loadStylesheet,
  })
  const candidates = [
    ...Object.keys(COLOR_TOKENS).map((name) => `bg-${name}`),
    'font-display',
    'font-sans',
    'rounded-btn',
    'rounded-card',
    'rounded-map',
    'text-h1',
    'text-h2',
    'text-h3',
    'text-body',
    'text-caption',
    'text-ui',
    'text-data',
    'text-body-ui',
    'text-label',
    'text-table',
    'text-ink',
  ]
  builtCss = compiler.build(candidates)
})

/** WCAG 2.x relative luminance and contrast ratio of two `#rrggbb` colors. */
function luminance(hex: string): number {
  const channel = (shift: number) => {
    const value = (parseInt(hex.slice(1), 16) >> shift) & 255
    const c = value / 255
    return c <= 0.03928 ? c / 12.92 : ((c + 0.055) / 1.055) ** 2.4
  }
  return 0.2126 * channel(16) + 0.7152 * channel(8) + 0.0722 * channel(0)
}
function contrast(a: string, b: string): number {
  const [hi, lo] = [luminance(a), luminance(b)].sort((x, y) => y - x)
  return (hi + 0.05) / (lo + 0.05)
}

/** Text/background pairs the components actually render. Normal text needs WCAG AA: 4.5:1. */
const TEXT_ON_BACKGROUND: [text: string, background: string][] = [
  ['ink', 'white'],
  ['ink', 'surface'],
  ['muted', 'white'],
  ['muted', 'surface'],
  ['muted', 'map'],
  ['muted', 'success-bg'],
  ['muted', 'warning-bg'],
  ['muted', 'danger-bg'],
  ['muted', 'info-bg'],
  ['brand', 'white'],
  ['brand', 'surface'],
  ['white', 'brand'],
  ['white', 'brand-2'],
  ['white', 'ink'],
  ['accent', 'ink'],
  ['accent', 'brand'],
  ['line', 'ink'],
  ['danger-fg', 'white'],
  ['danger-fg', 'surface'],
  ['danger-fg', 'danger-bg'],
  ['success-fg', 'white'],
  ['success-fg', 'surface'],
  ['success-fg', 'success-bg'],
  ['info-fg', 'white'],
  ['info-fg', 'info-bg'],
  ['warning-fg', 'white'],
  ['warning-fg', 'surface'],
  ['warning-fg', 'warning-bg'],
]

describe('design tokens', () => {
  it('renders an element with the bg-brand class', () => {
    render(<div data-testid="brand-block" className="bg-brand" />)
    expect(screen.getByTestId('brand-block')).toHaveClass('bg-brand')
  })

  it.each(Object.entries(COLOR_TOKENS))('compiles color token %s to %s', (name, hex) => {
    expect(builtCss).toContain(`--color-${name}: ${hex};`)
  })

  it('compiles the font families for display and sans', () => {
    expect(builtCss).toMatch(/--font-display: 'Raleway'/)
    expect(builtCss).toMatch(/--font-sans: 'Inter'/)
  })

  it('compiles the radii for buttons, cards and maps', () => {
    expect(builtCss).toContain('--radius-btn: 8px;')
    expect(builtCss).toContain('--radius-card: 16px;')
    expect(builtCss).toContain('--radius-map: 24px;')
  })

  it('compiles the type scale with sizes and weights from tokens.md', () => {
    expect(builtCss).toContain('--text-h1: 3rem;')
    expect(builtCss).toContain('--text-h1--font-weight: 800;')
    expect(builtCss).toContain('--text-h2: 2rem;')
    expect(builtCss).toContain('--text-h2--font-weight: 700;')
    expect(builtCss).toContain('--text-h3: 1.25rem;')
    expect(builtCss).toContain('--text-h3--font-weight: 600;')
    expect(builtCss).toContain('--text-body: 1rem;')
    expect(builtCss).toContain('--text-caption: 0.75rem;')
    expect(builtCss).toContain('--text-data: 1.25rem;')
    expect(builtCss).toContain('--text-data--font-weight: 600;')
    expect(builtCss).toContain('--text-table: 0.8125rem;')
  })

  it('applies the base layer: body in sans/ink/white and headings in display', () => {
    expect(builtCss).toMatch(/body\s*{[^}]*font-family:\s*var\(--font-sans\)/)
    expect(builtCss).toMatch(/body\s*{[^}]*color:\s*var\(--color-ink\)/)
    expect(builtCss).toMatch(/body\s*{[^}]*background-color:\s*var\(--color-white\)/)
    expect(builtCss).toMatch(/h1[^{]*{[^}]*font-family:\s*var\(--font-display\)/)
  })

  it.each(TEXT_ON_BACKGROUND)('text-%s on bg-%s meets WCAG AA (4.5:1)', (text, background) => {
    const ratio = contrast(COLOR_TOKENS[text], COLOR_TOKENS[background])
    expect(ratio).toBeGreaterThanOrEqual(4.5)
  })

  it('stops animations and transitions when the user prefers reduced motion', () => {
    expect(builtCss).toMatch(
      /@media \(prefers-reduced-motion: reduce\)\s*{[^@]*animation:\s*none[^@]*transition:\s*none/,
    )
  })

  it('draws the focus-visible ring in the accent color', () => {
    expect(builtCss).toMatch(/:focus-visible\s*{[^}]*outline:\s*2px solid var\(--color-accent\)/)
  })
})
