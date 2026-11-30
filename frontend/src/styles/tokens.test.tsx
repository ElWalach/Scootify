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
  muted: '#6b6b6b',
  'success-bg': '#e3f3e6',
  'success-fg': '#2e7d4f',
  'danger-bg': '#fce8e6',
  'danger-fg': '#c0392b',
  'info-bg': '#e5edfb',
  'info-fg': '#2f5da8',
  'warning-bg': '#ffe3d3',
  'warning-fg': '#b4572b',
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

  it('draws the focus-visible ring in the accent color', () => {
    expect(builtCss).toMatch(/:focus-visible\s*{[^}]*outline:\s*2px solid var\(--color-accent\)/)
  })
})
