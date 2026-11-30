import type { Wallet } from '../../../api/types'
import { Badge } from '../../../components/ui'
import { formatPLN } from '../../../lib/format'

function packageLabel({ nazwa, pozostaleMinuty }: NonNullable<Wallet['aktywnyPakiet']>) {
  return pozostaleMinuty === null
    ? `${nazwa}: bez limitu minut`
    : `${nazwa}: zostało ${pozostaleMinuty} min`
}

const formatDate = (iso: string) => new Date(iso).toLocaleDateString('pl-PL')

/** Brand card: balance + active package with remaining minutes and expiry. */
export function BalanceCard({ wallet }: { wallet: Wallet }) {
  const pkg = wallet.aktywnyPakiet
  return (
    <section
      aria-label="Saldo"
      className="rounded-card bg-brand relative flex flex-col items-start gap-2 overflow-hidden p-6 text-white"
    >
      <span
        aria-hidden
        className="bg-brand-2 absolute -top-10 -right-5 size-40 rounded-full opacity-60"
      />
      <span
        aria-hidden
        className="border-accent absolute top-0 -right-3 size-24 rounded-full border-[16px]"
      />
      <p className="text-body-ui relative text-white/70">Dostępne środki</p>
      <p className="font-display relative text-5xl font-extrabold" data-testid="balance">
        {formatPLN(wallet.saldo)}
      </p>
      <div className="relative mt-1 flex flex-col items-start gap-1">
        {pkg ? (
          <Badge tone="warning">{packageLabel(pkg)}</Badge>
        ) : (
          <Badge tone="neutral">Brak aktywnego pakietu</Badge>
        )}
        {pkg?.waznyDo && (
          <p className="text-label text-white/70">Ważny do {formatDate(pkg.waznyDo)}</p>
        )}
      </div>
    </section>
  )
}
