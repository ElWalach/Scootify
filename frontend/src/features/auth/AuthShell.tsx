import type { ReactNode } from 'react'
import { Logo, Spinner } from '../../components/ui'

/** Two-column auth screen: brand panel (desktop only) + centred form column. */
export function AuthShell({
  title,
  subtitle,
  children,
}: {
  title: string
  subtitle: string
  children: ReactNode
}) {
  return (
    <div className="grid min-h-[calc(100dvh-4rem)] lg:grid-cols-[620fr_820fr]">
      <aside
        aria-hidden
        className="bg-brand relative hidden flex-col justify-between overflow-hidden p-16 text-white lg:flex"
      >
        <Logo variant="inverse" className="h-9 self-start" />
        <div className="border-accent/25 absolute top-[90px] left-[270px] size-[420px] rounded-full border-[30px]" />
        <div className="border-accent/50 absolute top-[150px] left-[330px] size-[300px] rounded-full border-[30px]" />
        <div className="border-accent absolute top-[210px] left-[390px] size-[180px] rounded-full border-[30px]" />
        <div className="relative flex flex-col gap-5">
          <p className="font-display text-[56px] leading-[66px] font-extrabold">
            Zarządzaj flotą.
            <br />
            Jedź dalej.
          </p>
          <p className="text-body text-line">Tysiące przejazdów dziennie. Jedna aplikacja.</p>
        </div>
      </aside>
      <section className="flex items-center justify-center px-4 py-10 md:px-8">
        <div className="flex w-full max-w-[420px] flex-col gap-6">
          <header className="flex flex-col gap-2">
            <h1 className="text-h2 text-brand">{title}</h1>
            <p className="text-body-ui text-muted">{subtitle}</p>
          </header>
          {children}
        </div>
      </section>
    </div>
  )
}

export function AuthLoading() {
  return (
    <div className="flex min-h-[calc(100dvh-4rem)] items-center justify-center">
      <Spinner size={32} />
    </div>
  )
}

export function ErrorBanner({ message }: { message: string }) {
  return (
    <div
      role="alert"
      className="bg-danger-bg text-danger-fg rounded-btn text-body-ui px-4 py-3 font-semibold"
    >
      {message}
    </div>
  )
}
