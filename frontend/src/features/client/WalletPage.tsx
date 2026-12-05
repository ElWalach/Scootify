import { useEffect, useState } from 'react'
import { useNavigate, useSearchParams } from 'react-router-dom'
import { useWallet } from '../../api/account'
import { ErrorState, Spinner } from '../../components/ui'
import { formatPLN } from '../../lib/format'
import { BalanceCard } from './wallet/BalanceCard'
import { Packages } from './wallet/Packages'
import { TopUp } from './wallet/TopUp'
import { TransactionList } from './wallet/TransactionList'
import { safeNext } from './wallet/utils'

/**
 * `/app/portfel` – balance, top-up, packages and the transaction ledger (spec K-2). Phones: one column. Desktop:
 * balance and top-up on the left, packages and transactions on the right.
 */
export default function WalletPage() {
  const wallet = useWallet()
  const navigate = useNavigate()
  const [params] = useSearchParams()
  const next = safeNext(params.get('next'))
  const [notice, setNotice] = useState<string | null>(null)

  useEffect(() => {
    if (!notice) return
    const timer = setTimeout(() => setNotice(null), 5000)
    return () => clearTimeout(timer)
  }, [notice])

  return (
    <div className="flex flex-col gap-6 px-5 pt-6 pb-8 lg:mx-auto lg:grid lg:w-full lg:max-w-5xl lg:grid-cols-2 lg:items-start lg:gap-6 lg:px-8 lg:pt-8">
      <h1 className="text-h2 text-brand lg:col-span-2">Portfel</h1>

      {wallet.isPending && (
        <div className="flex justify-center py-12 lg:col-span-2">
          <Spinner size={32} />
        </div>
      )}
      {wallet.isError && (
        <div className="lg:col-span-2">
          <ErrorState message="Nie udało się pobrać portfela." onRetry={() => wallet.refetch()} />
        </div>
      )}
      {wallet.data && (
        <div className="flex flex-col gap-6">
          <BalanceCard wallet={wallet.data} />
          <TopUp
            card={wallet.data.metodaPlatnosci}
            onChangeCard={() => setNotice('Zmiana karty nie jest jeszcze dostępna.')}
            onDone={(saldo) => {
              if (next) navigate(next, { replace: true })
              else setNotice(`Portfel doładowany. Dostępne środki: ${formatPLN(saldo)}.`)
            }}
          />
        </div>
      )}

      <div className="flex flex-col gap-6">
        {wallet.data && <Packages onBought={(name) => setNotice(`Kupiono: ${name}.`)} />}

        <section aria-labelledby="transactions-heading" className="flex flex-col gap-3">
          <h2 id="transactions-heading" className="text-h3 text-ink">
            Ostatnie transakcje
          </h2>
          <TransactionList />
        </section>
      </div>

      <div aria-live="polite" role="status" className="contents">
        {notice && (
          <p className="bg-ink rounded-card text-body-ui fixed inset-x-5 bottom-24 z-20 mx-auto max-w-[440px] px-4 py-3 text-white shadow-xl lg:bottom-6">
            {notice}
          </p>
        )}
      </div>
    </div>
  )
}
