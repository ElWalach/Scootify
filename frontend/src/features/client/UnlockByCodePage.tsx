import { useMutation } from '@tanstack/react-query'
import { useState } from 'react'
import type { FormEvent } from 'react'
import { Navigate, useNavigate } from 'react-router-dom'
import { useActiveRide } from '../../api/rides'
import { Button, Field, Spinner } from '../../components/ui'
import { CODE_MAX_LENGTH, lookupScooterByCode } from './ride/lookup'

/** `/app/odblokuj` – the scooter code is typed in; the match leads to `/app/odblokuj/:id`. */
export default function UnlockByCodePage() {
  const navigate = useNavigate()
  const activeRide = useActiveRide()
  const [code, setCode] = useState('')
  const [error, setError] = useState<string | null>(null)
  const lookup = useMutation({ mutationFn: lookupScooterByCode })

  if (activeRide.data) return <Navigate to="/app/przejazd" replace />

  const onSubmit = async (event: FormEvent<HTMLFormElement>) => {
    event.preventDefault()
    if (lookup.isPending) return
    setError(null)
    try {
      const scooter = await lookup.mutateAsync(code)
      navigate(`/app/odblokuj/${scooter.id}`)
    } catch (err) {
      setError(err instanceof Error ? err.message : 'Nie udało się wyszukać hulajnogi.')
    }
  }

  return (
    <div className="flex flex-col gap-6 px-5 pt-6 pb-8 lg:mx-auto lg:w-full lg:max-w-5xl lg:px-8 lg:pt-8">
      <h1 className="text-h2 text-brand">Odblokuj hulajnogę</h1>
      {activeRide.isPending ? (
        <div className="flex justify-center py-12">
          <Spinner size={32} />
        </div>
      ) : (
        <form noValidate onSubmit={onSubmit} className="flex flex-col gap-5">
          <p className="text-body-ui text-muted">Wpisz kod hulajnogi z kierownicy.</p>
          {/* TODO(#45): add the camera QR scanner here once the scanner component exists. */}
          <Field
            label="Kod hulajnogi"
            name="kod"
            placeholder="np. SC-0427"
            autoComplete="off"
            autoCapitalize="characters"
            spellCheck={false}
            maxLength={CODE_MAX_LENGTH}
            value={code}
            onChange={(e) => setCode(e.target.value)}
            hint="Kod znajdziesz na kierownicy, obok kodu QR."
            error={error ?? undefined}
          />
          <Button type="submit" fullWidth loading={lookup.isPending}>
            Dalej
          </Button>
        </form>
      )}
    </div>
  )
}
