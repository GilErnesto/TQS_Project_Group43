import { useEffect, useRef } from 'react'
import { createPortal } from 'react-dom'
import { PaymentPanel } from './PaymentPanel'

interface Props {
  intro: string
  submitLabel: string
  onSaved: () => void
  onClose: () => void
}

export function PaymentDialog({ intro, submitLabel, onSaved, onClose }: Props) {
  const closeRef= useRef<HTMLButtonElement>(null)

  useEffect(() => {
    closeRef.current?.focus()
    function onKey(event: KeyboardEvent) {
      if (event.key === 'Escape') {
        onClose()
      }
    }
    document.addEventListener('keydown', onKey)
    return () => document.removeEventListener('keydown', onKey)
  }, [onClose])

  return createPortal(
    <>
      <button className="backdrop" type="button" tabIndex={-1} aria-hidden="true" onClick={onClose} />
      <div className="modal" role="dialog" aria-modal="true" aria-labelledby="payment-dialog-title">
        <div className="drawer-head">
          <span />
          <h2 id="payment-dialog-title">Adicionar método de pagamento</h2>
          <button ref={closeRef} className="button quiet" type="button" onClick={onClose}>Fechar</button>
        </div>
        <div className="drawer-body">
          <PaymentPanel intro={intro} submitLabel={submitLabel} onSaved={onSaved} />
        </div>
      </div>
    </>,
    document.body,
  )
}
