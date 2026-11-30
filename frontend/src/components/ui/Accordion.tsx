import clsx from 'clsx'
import { ChevronDown } from 'lucide-react'
import { useId, useState } from 'react'
import type { ReactNode } from 'react'

export type AccordionItem = { id: string; title: string; content: ReactNode }
type AccordionProps = { items: AccordionItem[]; defaultOpenId?: string; className?: string }

/** FAQ accordion; one panel open at a time. Headers are real buttons, so Enter/Space toggle natively. */
export function Accordion({ items, defaultOpenId, className }: AccordionProps) {
  const [openId, setOpenId] = useState<string | undefined>(defaultOpenId)
  const base = useId()
  return (
    <div className={clsx('divide-line border-line divide-y border-y', className)}>
      {items.map((item) => {
        const open = item.id === openId
        const buttonId = `${base}-${item.id}-button`
        const panelId = `${base}-${item.id}-panel`
        return (
          <div key={item.id}>
            <h3>
              <button
                type="button"
                id={buttonId}
                aria-expanded={open}
                aria-controls={panelId}
                onClick={() => setOpenId(open ? undefined : item.id)}
                className="text-h3 text-brand flex w-full items-center justify-between gap-4 py-4 text-left"
              >
                {item.title}
                <ChevronDown
                  aria-hidden
                  size={20}
                  className={clsx('shrink-0 transition-transform', open && 'rotate-180')}
                />
              </button>
            </h3>
            <div
              id={panelId}
              role="region"
              aria-labelledby={buttonId}
              hidden={!open}
              className="text-body text-ink pb-4"
            >
              {item.content}
            </div>
          </div>
        )
      })}
    </div>
  )
}
