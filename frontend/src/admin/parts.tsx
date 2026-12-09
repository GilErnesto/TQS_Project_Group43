import { useState, type ReactNode } from 'react'
import type { Resource } from './useResource'

export function Loading({ resource, what, onRetry, children }: {
  resource: Resource<unknown>
  what: string
  onRetry: () => void
  children: ReactNode
}) {
  if (resource.state === 'loading') {
    return <p className="muted" role="status">A carregar {what}…</p>
  }
  if (resource.state === 'error') {
    return (
      <div className="form">
        <p className="form-error" role="alert">{resource.message}</p>
        <div className="actions"><button className="button" type="button" onClick={onRetry}>Tentar outra vez</button></div>
      </div>
    )
  }
  return <>{children}</>
}

export function Confirm({ label, confirm, warning, disabled, onConfirm }: {
  label: string
  confirm: string
  warning: string
  disabled?: boolean
  onConfirm: () => void
}) {
  const [asking, setAsking]= useState(false)

  if (!asking) {
    return <button className="button danger" type="button" disabled={disabled} onClick={() => setAsking(true)}>{label}</button>
  }
  return (
    <div className="confirm" role="group" aria-label={label}>
      <p>{warning}</p>
      <div className="actions">
        <button className="button danger" type="button" disabled={disabled} onClick={() => { setAsking(false); onConfirm() }}>
          {confirm}
        </button>
        <button className="button quiet" type="button" onClick={() => setAsking(false)}>Cancelar</button>
      </div>
    </div>
  )
}

export function Done({ text }: { text: string | null }) {
  return text ? <p className="notice" role="status">{text}</p> : null
}
