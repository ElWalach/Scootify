import { Plus, Tag } from 'lucide-react'
import { useState } from 'react'
import { useAdminPricing, useSetPricingActive } from '../../../api/admin/pricing'
import type { AdminPricing } from '../../../api/admin/pricing'
import { ApiError } from '../../../api/client'
import { Button, EmptyState, ErrorState, Modal, Spinner } from '../../../components/ui'
import { PricingCard } from './PricingCard'
import { PricingForm } from './PricingForm'

/** "Cennik" tab: tariffs as cards with the active switch; create and edit in a modal. */
export function PricingTab() {
  const pricing = useAdminPricing()
  const setActive = useSetPricingActive()
  /** `'new'` opens an empty form, an entry opens it for editing, `null` keeps it closed. */
  const [editing, setEditing] = useState<AdminPricing | 'new' | null>(null)
  const close = () => setEditing(null)

  const header = (
    <div className="flex items-center justify-between gap-3">
      <h2 className="text-h3 text-ink">Taryfy</h2>
      <Button onClick={() => setEditing('new')}>
        <Plus aria-hidden size={18} />
        Dodaj taryfę
      </Button>
    </div>
  )

  let body
  if (pricing.isPending) {
    body = (
      <div className="flex justify-center py-12">
        <Spinner size={32} />
      </div>
    )
  } else if (pricing.isError) {
    body = <ErrorState message="Nie udało się pobrać cennika." onRetry={() => pricing.refetch()} />
  } else if (pricing.data.length === 0) {
    body = (
      <EmptyState
        icon={<Tag size={24} />}
        title="Brak taryf"
        description="Dodaj pierwszą taryfę, żeby klienci mogli ją wybrać."
        action={<Button onClick={() => setEditing('new')}>Dodaj taryfę</Button>}
      />
    )
  } else {
    const toggleError = setActive.error
    body = (
      <div className="flex flex-col gap-4">
        {toggleError && (
          <p
            role="alert"
            className="rounded-btn bg-danger-bg text-body-ui text-danger-fg px-4 py-3"
          >
            {toggleError instanceof ApiError ? toggleError.komunikat : toggleError.message}
          </p>
        )}
        <ul className="grid gap-4 md:grid-cols-2 xl:grid-cols-3">
          {pricing.data.map((entry) => (
            <PricingCard
              key={entry.id}
              entry={entry}
              toggling={setActive.isPending}
              onEdit={() => setEditing(entry)}
              onToggle={() => setActive.mutate({ id: entry.id, aktywny: !entry.aktywny })}
            />
          ))}
        </ul>
      </div>
    )
  }

  return (
    <div className="flex flex-col gap-4">
      {header}
      {body}
      <Modal
        open={editing !== null}
        onClose={close}
        title={editing === 'new' ? 'Nowa taryfa' : 'Edycja taryfy'}
        className="max-h-[90dvh] overflow-y-auto"
      >
        {editing !== null && (
          <PricingForm
            key={editing === 'new' ? 'new' : editing.id}
            entry={editing === 'new' ? undefined : editing}
            onDone={close}
          />
        )}
      </Modal>
    </div>
  )
}
