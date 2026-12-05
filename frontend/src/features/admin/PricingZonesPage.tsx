import { useState } from 'react'
import { Tabs } from '../../components/ui'
import { PricingTab } from './pricing/PricingTab'
import { ZonesTab } from './zones/ZonesTab'

type Section = 'cennik' | 'strefy'

/** `/admin/cennik` – tariffs (`/api/admin/pricing`) and zones (`/api/admin/zones`) in two tabs. */
export default function PricingZonesPage() {
  const [section, setSection] = useState<Section>('cennik')

  return (
    <div className="flex flex-col gap-6">
      <header className="flex flex-col gap-1">
        <h1 className="text-h2 text-brand">Cennik i usługi</h1>
        <p className="text-body-ui text-muted">Taryfy dla klientów i strefy na mapie</p>
      </header>
      {/* Only the open tab is mounted: the map must not initialise inside a hidden panel. */}
      <Tabs
        label="Sekcje cennika"
        value={section}
        onChange={(id) => setSection(id as Section)}
        items={[
          { id: 'cennik', label: 'Cennik', content: section === 'cennik' ? <PricingTab /> : null },
          { id: 'strefy', label: 'Strefy', content: section === 'strefy' ? <ZonesTab /> : null },
        ]}
      />
    </div>
  )
}
