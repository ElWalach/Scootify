import { useParams } from 'react-router-dom'
import { Placeholder } from '../../components/Placeholder'

/** Stub wired in src/routes.tsx for /admin/flota/nowa and /admin/flota/:id – #36 replaces the body. */
export default function ScooterFormPage() {
  const { id } = useParams()
  return <Placeholder title={id ? 'Edycja hulajnogi' : 'Nowa hulajnoga'} />
}
