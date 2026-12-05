import { render, screen } from '@testing-library/react'
import userEvent from '@testing-library/user-event'
import { beforeEach, describe, expect, it, vi } from 'vitest'
import { mockMap } from '../../test/mockReactLeaflet'
import { fixtureScooters, fixtureZones } from './fixtures'
import { LocateButton } from './LocateButton'
import { ScooterMap } from './ScooterMap'

vi.mock('react-leaflet', () => import('../../test/mockReactLeaflet'))

beforeEach(() => {
  vi.clearAllMocks()
})

describe('ScooterMap', () => {
  it('renders a labelled, focusable marker per scooter', () => {
    render(<ScooterMap scooters={fixtureScooters} />)
    expect(screen.getAllByRole('button')).toHaveLength(fixtureScooters.length)
    expect(
      screen.getByRole('button', { name: 'Hulajnoga SC-0427, bateria 82%' }),
    ).toBeInTheDocument()
  })

  it('is a named region landmark, so the map label is not put on a plain div', () => {
    render(<ScooterMap scooters={fixtureScooters} />)
    expect(screen.getByRole('region', { name: 'Mapa hulajnóg' })).toBeInTheDocument()
  })

  it('uses generic labels when details are hidden', () => {
    render(<ScooterMap scooters={fixtureScooters} hideDetails />)
    expect(screen.queryByRole('button', { name: /SC-0427/ })).toBeNull()
    expect(screen.getByRole('button', { name: 'Hulajnoga w serwisie' })).toBeInTheDocument()
  })

  it('calls onSelect with the clicked scooter', async () => {
    const onSelect = vi.fn()
    render(<ScooterMap scooters={fixtureScooters} onSelect={onSelect} />)
    await userEvent.click(screen.getByRole('button', { name: /SC-0428/ }))
    expect(onSelect).toHaveBeenCalledWith(fixtureScooters[1])
  })

  it('marks the selected scooter', () => {
    render(<ScooterMap scooters={fixtureScooters} selectedId={2} />)
    const selected = screen.getByRole('button', { name: /SC-0428/ })
    expect(selected).toHaveClass('scootify-pin--selected')
    expect(selected).toHaveAttribute('aria-pressed', 'true')
    expect(screen.getByRole('button', { name: /SC-0427/ })).toHaveAttribute('aria-pressed', 'false')
  })

  it('honours a custom pinVariant', () => {
    render(<ScooterMap scooters={fixtureScooters.slice(0, 1)} pinVariant={() => 'fault'} />)
    expect(screen.getByRole('button').innerHTML).toContain('scootify-glyph--fault')
  })

  it('renders zones, user location and the legend on request', () => {
    render(
      <ScooterMap
        scooters={fixtureScooters}
        zones={fixtureZones}
        userLocation={{ lat: 50.06, lng: 19.94 }}
        showLegend
      />,
    )
    expect(screen.getAllByTestId('zone')).toHaveLength(1)
    expect(screen.getByTestId('user-location')).toHaveAttribute('data-lat', '50.06')
    expect(screen.getByText('Dostępna (1)')).toBeInTheDocument()
    expect(screen.getByText('Strefa parkowania')).toBeInTheDocument()
  })

  it('renders an empty map without markers or legend', () => {
    render(<ScooterMap scooters={[]} />)
    expect(screen.getByTestId('map')).toBeInTheDocument()
    expect(screen.queryAllByRole('button')).toHaveLength(0)
    expect(screen.queryByRole('region', { name: 'Legenda' })).toBeNull()
  })

  it('uses the OSM tile layer by default', () => {
    render(<ScooterMap scooters={[]} />)
    expect(screen.getByTestId('tile-layer')).toHaveAttribute(
      'data-url',
      expect.stringContaining('openstreetmap.org'),
    )
  })

  it('fill mode: wrapper is absolute inset-0 and not relative or min-h-64', () => {
    render(<ScooterMap scooters={[]} fill />)
    const wrapper = screen.getByTestId('map').parentElement
    expect(wrapper).toHaveClass('absolute', 'inset-0')
    expect(wrapper).not.toHaveClass('relative')
    expect(wrapper).not.toHaveClass('min-h-64')
  })

  it('default mode: wrapper is relative min-h-64 and not absolute', () => {
    render(<ScooterMap scooters={[]} />)
    const wrapper = screen.getByTestId('map').parentElement
    expect(wrapper).toHaveClass('relative', 'min-h-64')
    expect(wrapper).not.toHaveClass('absolute')
  })

  it('map container fills the wrapper with absolute inset-0', () => {
    render(<ScooterMap scooters={[]} />)
    expect(screen.getByTestId('map')).toHaveClass('absolute', 'inset-0')
    expect(screen.getByTestId('map')).not.toHaveClass('size-full')
  })

  it('passes className to the wrapper alongside the fill classes', () => {
    render(<ScooterMap scooters={[]} fill className="rounded-card" />)
    const wrapper = screen.getByTestId('map').parentElement
    expect(wrapper).toHaveClass('rounded-card', 'absolute', 'inset-0')
  })
})

describe('LocateButton', () => {
  function setGeolocation(value: unknown) {
    Object.defineProperty(navigator, 'geolocation', { value, configurable: true })
  }

  it('flies to the position and reports it', async () => {
    const getCurrentPosition = vi.fn((ok: PositionCallback) =>
      ok({ coords: { latitude: 50.07, longitude: 19.95 } } as GeolocationPosition),
    )
    setGeolocation({ getCurrentPosition })
    const onLocate = vi.fn()
    render(<LocateButton onLocate={onLocate} />)
    await userEvent.click(screen.getByRole('button', { name: 'Pokaż moją lokalizację' }))
    expect(mockMap.flyTo).toHaveBeenCalledWith({ lat: 50.07, lng: 19.95 }, 15)
    expect(onLocate).toHaveBeenCalledWith({ lat: 50.07, lng: 19.95 })
  })

  it('shows a message when permission is denied', async () => {
    setGeolocation({
      getCurrentPosition: (_ok: PositionCallback, fail: PositionErrorCallback) =>
        fail({} as GeolocationPositionError),
    })
    render(<LocateButton />)
    await userEvent.click(screen.getByRole('button', { name: 'Pokaż moją lokalizację' }))
    expect(screen.getByRole('status')).toHaveTextContent(
      'Nie udało się ustalić Twojej lokalizacji.',
    )
    expect(mockMap.flyTo).not.toHaveBeenCalled()
  })

  it('degrades gracefully without geolocation support', async () => {
    const original = Object.getOwnPropertyDescriptor(navigator, 'geolocation')
    // @ts-expect-error – simulate a browser without the API
    delete navigator.geolocation
    render(<LocateButton />)
    await userEvent.click(screen.getByRole('button', { name: 'Pokaż moją lokalizację' }))
    expect(screen.getByRole('status')).toHaveTextContent('nie obsługuje lokalizacji')
    if (original) Object.defineProperty(navigator, 'geolocation', original)
  })
})
