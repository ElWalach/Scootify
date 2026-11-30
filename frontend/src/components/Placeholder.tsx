/** Stand-in for screens that are built in later tickets. */
export function Placeholder({ title }: { title: string }) {
  return (
    <section className="flex flex-col items-center gap-2 px-4 py-16 text-center">
      <h1 className="text-h2 text-brand">{title}</h1>
      <p className="text-body text-muted">Wkrótce</p>
    </section>
  )
}
