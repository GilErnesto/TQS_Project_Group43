import { useCallback, useState } from 'react'
import { ApiError, api, messageOf } from '../api/client'
import { inPortuguese } from '../api/messages'
import type { Charge } from '../api/types'
import { euros } from './format'
import { PaymentDialog } from './PaymentDialog'

const NO_PAYMENT_METHOD= inPortuguese('Add a payment method before paying.')

interface Props {
  charge: Charge
  onPaid: (charge: Charge) => void
}

export function PayButton({ charge, onPaid }: Props) {
  const [sending, setSending]= useState(false)
  const [error, setError]= useState<string | null>(null)
  const [missingMethod, setMissingMethod]= useState(false)
  const [asking, setAsking]= useState(false)
  const closeDialog= useCallback(() => setAsking(false), [])

  async function pay() {
    setSending(true)
    setError(null)
    try {
      onPaid(await api.post<Charge>(`/api/user/charges/${charge.id}/pay`))
    } catch (e) {
      setError(messageOf(e))
      if (e instanceof ApiError && e.status === 409 && e.message === NO_PAYMENT_METHOD) {
        setMissingMethod(true)
        setAsking(true)
      }
    } finally {
      setSending(false)
    }
  }

  function saved() {
    setAsking(false)
    setMissingMethod(false)
    pay()
  }

  return (
    <div className="pay">
      <button className="button primary" type="button" disabled={sending} onClick={pay}>
        {sending ? 'A pagar…' : `Pagar ${euros(charge.amount)}`}
      </button>
      {error && <p className="form-error" role="alert">{error}</p>}
      {missingMethod && !asking && (
        <button className="button" type="button" onClick={() => setAsking(true)}>Adicionar método de pagamento</button>
      )}
      {asking && (
        <PaymentDialog
          intro={`Adicione um método de pagamento para pagar ${euros(charge.amount)}.`}
          submitLabel="Guardar e pagar"
          onSaved={saved}
          onClose={closeDialog} />
      )}
    </div>
  )
}
