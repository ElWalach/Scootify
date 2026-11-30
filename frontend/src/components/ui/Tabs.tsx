import clsx from 'clsx'
import { useId, useState } from 'react'
import type { KeyboardEvent, ReactNode } from 'react'

export type TabItem = { id: string; label: ReactNode; content?: ReactNode }
type TabsProps = {
  items: TabItem[]
  label: string
  value?: string
  defaultValue?: string
  onChange?: (id: string) => void
  className?: string
}

/** Accessible tabs (roving tabindex, ←/→/Home/End). Controlled via `value`, or uncontrolled via `defaultValue`. */
export function Tabs({ items, label, value, defaultValue, onChange, className }: TabsProps) {
  const [inner, setInner] = useState(defaultValue ?? items[0]?.id)
  const base = useId()
  const active = value ?? inner

  const select = (id: string) => {
    setInner(id)
    onChange?.(id)
    document.getElementById(`${base}-${id}-tab`)?.focus()
  }

  const onKeyDown = (e: KeyboardEvent) => {
    const index = items.findIndex((i) => i.id === active)
    const last = items.length - 1
    const next =
      e.key === 'ArrowRight'
        ? (index + 1) % items.length
        : e.key === 'ArrowLeft'
          ? (index - 1 + items.length) % items.length
          : e.key === 'Home'
            ? 0
            : e.key === 'End'
              ? last
              : undefined
    if (next === undefined) return
    e.preventDefault()
    select(items[next].id)
  }

  return (
    <div className={className}>
      <div role="tablist" aria-label={label} className="border-line flex gap-1 border-b">
        {items.map((item) => {
          const selected = item.id === active
          return (
            <button
              key={item.id}
              role="tab"
              type="button"
              id={`${base}-${item.id}-tab`}
              aria-selected={selected}
              aria-controls={`${base}-${item.id}-panel`}
              tabIndex={selected ? 0 : -1}
              onClick={() => select(item.id)}
              onKeyDown={onKeyDown}
              className={clsx(
                'text-ui -mb-px border-b-2 px-4 py-2.5',
                selected
                  ? 'border-brand text-brand'
                  : 'text-muted hover:text-ink border-transparent',
              )}
            >
              {item.label}
            </button>
          )
        })}
      </div>
      {items.map((item) => (
        <div
          key={item.id}
          role="tabpanel"
          id={`${base}-${item.id}-panel`}
          aria-labelledby={`${base}-${item.id}-tab`}
          hidden={item.id !== active}
          className="pt-4"
        >
          {item.content}
        </div>
      ))}
    </div>
  )
}
