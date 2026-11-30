import { Button, Modal } from '../../../components/ui'

type Props = {
  open: boolean
  pending: boolean
  onClose: () => void
  onConfirm: () => void
}

/** Confirmation before `POST /api/rides/{id}/end`. No coordinates are sent (the server simulates the end point). */
export function EndRideDialog({ open, pending, onClose, onConfirm }: Props) {
  return (
    <Modal open={open} onClose={onClose} title="Zakończyć przejazd?">
      <p className="text-body-ui text-muted mb-6">
        Przejazd zostanie zakończony i rozliczony z Twojego portfela.
      </p>
      <div className="flex gap-3">
        <Button variant="outline" className="flex-1" onClick={onClose} disabled={pending}>
          Anuluj
        </Button>
        <Button className="flex-1" loading={pending} onClick={onConfirm}>
          Zakończ przejazd
        </Button>
      </div>
    </Modal>
  )
}
