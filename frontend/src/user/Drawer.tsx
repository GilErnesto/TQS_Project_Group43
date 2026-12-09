import { useEffect, useRef, useState, type ReactNode } from 'react'

export interface DrawerSection {
  id: string
  title: string
  content: ReactNode
}

interface Props {
  sections: DrawerSection[]
  initial: string | null
  side?: 'left' | 'right'
  onClose: () => void
}

export function Drawer({ sections, initial, side= 'left', onClose }: Props) {
  const [open, setOpen]= useState<string | null>(initial)
  const closeRef= useRef<HTMLButtonElement>(null)
  const section= sections.find(s => s.id === open)
  const hasMenu= sections.length > 1

  useEffect(() => {
    closeRef.current?.focus()
  }, [open])

  useEffect(() => {
    function onKey(event: KeyboardEvent) {
      if (event.key === 'Escape') {
        onClose()
      }
    }
    document.addEventListener('keydown', onKey)
    return () => document.removeEventListener('keydown', onKey)
  }, [onClose])

  return (
    <>
      <button className="backdrop" type="button" tabIndex={-1} aria-hidden="true" onClick={onClose} />
      <div className={side === 'right' ? 'drawer right' : 'drawer'} role="dialog" aria-modal="true" aria-labelledby="drawer-title">
        <div className="drawer-head">
          {section && hasMenu
            ? <button className="button quiet" type="button" onClick={() => setOpen(null)}>Voltar</button>
            : <span />}
          <h2 id="drawer-title">{section?.title ?? 'Menu'}</h2>
          <button ref={closeRef} className="button quiet" type="button" onClick={onClose}>Fechar</button>
        </div>
        <div className="drawer-body">
          {section ? section.content : (
            <ul className="drawer-nav">
              {sections.map(s => (
                <li key={s.id}>
                  <button type="button" onClick={() => setOpen(s.id)}>
                    {s.title}
                  </button>
                </li>
              ))}
            </ul>
          )}
        </div>
      </div>
    </>
  )
}
