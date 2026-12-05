import { useEffect, useState } from 'react'
import { useNavigate } from 'react-router-dom'
import { useStartTask } from '../../../api/service/tasks'
import type { ServiceTask } from '../../../api/service/tasks'
import { DEFAULT_CENTER } from '../../../components/map'
import type { LatLng } from '../../../components/map/types'
import { ApiError } from '../../../api/client'
import { startTarget } from './display'

/**
 * The serwisant's position, used for the distances: browser geolocation when it is granted, otherwise the
 * city centre (the fleet is in Kraków). Lists sorted by distance re-query when the position arrives.
 */
export function useServiceLocation(): LatLng {
  const [position, setPosition] = useState<LatLng>(DEFAULT_CENTER)
  useEffect(() => {
    if (!('geolocation' in navigator)) return
    navigator.geolocation.getCurrentPosition(
      ({ coords }) => setPosition({ lat: coords.latitude, lng: coords.longitude }),
      () => undefined,
      { timeout: 10_000, maximumAge: 60_000 },
    )
  }, [])
  return position
}

/**
 * "Rozpocznij": starts the task, then opens the screen of its type (`startTarget`). Types without a screen keep
 * the serwisant on the page and show a short notice.
 */
export function useStartServiceTask() {
  const navigate = useNavigate()
  const start = useStartTask()
  const [notice, setNotice] = useState<string | null>(null)

  const startTask = (task: ServiceTask) => {
    setNotice(null)
    start.mutate(task.id, {
      onSuccess: (started) => {
        const to = startTarget(started)
        if (to) navigate(to)
        else setNotice('Zadanie rozpoczęte.')
      },
    })
  }

  return {
    startTask,
    /** Id of the task being started right now, to show a spinner on its button. */
    startingId: start.isPending ? start.variables : null,
    error: start.error
      ? start.error instanceof ApiError
        ? start.error.komunikat
        : 'Nie udało się rozpocząć zadania. Spróbuj ponownie.'
      : null,
    notice,
  }
}
