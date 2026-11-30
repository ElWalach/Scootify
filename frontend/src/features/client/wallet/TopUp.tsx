import clsx from 'clsx'
import { Wallet as WalletIcon } from 'lucide-react'
import { useState } from 'react'
import type { FormEvent } from 'react'
import { useTopUp } from '../../../api/account'
import { ApiError } from '../../../api/client'
import type { Wallet } from '../../../api/types'
import { Button, Field, Modal } from '../../../components/ui'
import { formatPLN } from '../../../lib/format'
import { MAX_TOPUP, MIN_TOPUP, formatPrice, parseTopUpAmount } from './utils'

const QUICK = [20, 50, 100] as const
type Choice = (typeof QUICK)[number] | 'inna'

type TopUpProps = {
  card: Wallet['metodaPlatnosci']
  onChangeCard: () => void
  /** Called after a successful top-up (toast, `?next=` redirect). */
  onDone: (newBalance: number) => void
}

const OPTION =
  'rounded-card border text-ui h-12 flex-1 transition-colors ' +
  'hover:bg-surface aria-pressed:border-brand aria-pressed:bg-danger-bg'

/** Quick amounts + custom amount → confirm modal (fictional card) → `POST /api/me/wallet/topup`. */
export function TopUp({ card, onChangeCard, onDone }: TopUpProps) {
  const [choice, setChoice] = useState<Choice>(50)
  const [custom, setCustom] = useState('')
  const [submitted, setSubmitted] = useState(false)
  const [confirming, setConfirming] = useState(false)
  const topUp = useTopUp()

  const parsed = choice === 'inna' ? parseTopUpAmount(custom) : { amount: choice }
  const amount = 'amount' in parsed ? parsed.amount : null
  const customError =
    choice === 'inna' && 'error' in parsed && (submitted || custom !== '')
      ? parsed.error
      : undefined

  const close = () => {
    setConfirming(false)
    topUp.reset()
  }

  const onSubmit = (e: FormEvent) => {
    e.preventDefault()
    setSubmitted(true)
    if (amount !== null) setConfirming(true)
  }

  const confirm = () => {
    if (amount === null) return
    topUp.mutate(amount, {
      onSuccess: ({ saldo }) => {
        setConfirming(false)
        setCustom('')
        setSubmitted(false)
        onDone(saldo)
      },
    })
  }

  const cardLabel = `${card.typ === 'karta' ? 'Visa' : card.typ} •••• ${card.ostatnie4}`
  const serverError =
    topUp.error instanceof ApiError
      ? (topUp.error.pola.kwota ?? topUp.error.message)
      : topUp.error?.message

  return (
    <section aria-labelledby="topup-heading" className="flex flex-col gap-3">
      <h2 id="topup-heading" className="text-h3 text-ink">
        Doładuj portfel
      </h2>
      <form onSubmit={onSubmit} noValidate className="flex flex-col gap-3">
        <div className="flex gap-2">
          {QUICK.map((value) => (
            <button
              key={value}
              type="button"
              aria-pressed={choice === value}
              onClick={() => setChoice(value)}
              className={clsx(OPTION, 'border-line bg-white')}
            >
              {value} zł
            </button>
          ))}
          <button
            type="button"
            aria-pressed={choice === 'inna'}
            onClick={() => setChoice('inna')}
            className={clsx(OPTION, 'border-line bg-white')}
          >
            Inna
          </button>
        </div>
        {choice === 'inna' && (
          <Field
            label="Kwota doładowania (zł)"
            inputMode="decimal"
            autoComplete="off"
            placeholder="np. 75"
            hint={`Od ${MIN_TOPUP} do ${MAX_TOPUP} zł, maksymalnie 2 miejsca po przecinku.`}
            value={custom}
            onChange={(e) => setCustom(e.target.value)}
            error={customError}
          />
        )}
        <div className="rounded-card border-line flex items-center gap-4 border bg-white p-4">
          <span
            aria-hidden
            className="bg-surface text-ink flex size-9 shrink-0 items-center justify-center rounded-full"
          >
            <WalletIcon size={18} />
          </span>
          <span className="text-ui text-ink flex-1">{cardLabel}</span>
          <button
            type="button"
            onClick={onChangeCard}
            className="text-body-ui text-brand font-semibold hover:underline"
          >
            Zmień
          </button>
        </div>
        <Button type="submit" fullWidth>
          {amount !== null ? `Doładuj ${formatPrice(amount)}` : 'Doładuj'}
        </Button>
      </form>

      <Modal open={confirming} onClose={close} title="Potwierdź doładowanie">
        <div className="flex flex-col gap-4">
          <p className="text-body-ui text-ink">
            Doładujesz portfel kwotą <strong>{amount !== null && formatPLN(amount)}</strong> z karty{' '}
            <strong>{cardLabel}</strong>. To symulacja – nic nie zostanie pobrane z prawdziwej
            karty.
          </p>
          {serverError && (
            <p role="alert" className="text-body-ui text-danger-fg">
              {serverError}
            </p>
          )}
          <div className="flex gap-3">
            <Button variant="outline" fullWidth onClick={close}>
              Anuluj
            </Button>
            <Button fullWidth onClick={confirm} loading={topUp.isPending}>
              Potwierdź
            </Button>
          </div>
        </div>
      </Modal>
    </section>
  )
}
