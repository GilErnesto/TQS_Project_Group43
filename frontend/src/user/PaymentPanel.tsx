import { useEffect, useState, type FormEvent } from 'react'
import { ApiError, api, messageOf } from '../api/client'
import type { PaymentMethod } from '../api/types'
import { dayAndTime } from './format'

type Load= { state: 'loading' } | { state: 'error'; message: string } | { state: 'ready'; method: PaymentMethod | null }

interface Props {
  intro?: string
  submitLabel?: string
  onSaved?: () => void
}

export function PaymentPanel({ intro, submitLabel, onSaved }: Props= {}) {
  const [load, setLoad]= useState<Load>({ state: 'loading' })
  const [type, setType]= useState<'CARD' | 'MB_WAY'>('CARD')
  const [cardNumber, setCardNumber]= useState('')
  const [expiryMonth, setExpiryMonth]= useState('')
  const [expiryYear, setExpiryYear]= useState('')
  const [cvc, setCvc]= useState('')
  const [phoneNumber, setPhoneNumber]= useState('')
  const [sending, setSending]= useState(false)
  const [error, setError]= useState<string | null>(null)

  useEffect(() => {
    api.get<PaymentMethod>('/api/user/payment-method')
      .then(method => setLoad({ state: 'ready', method }))
      .catch(e => setLoad(e instanceof ApiError && e.status === 404
        ? { state: 'ready', method: null }
        : { state: 'error', message: messageOf(e) }))
  }, [])

  async function save(event: FormEvent) {
    event.preventDefault()
    const body= type === 'CARD'
      ? { type, cardNumber: cardNumber.replace(/\s/g, ''), expiryMonth, expiryYear, cvc }
      : { type, phoneNumber: phoneNumber.replace(/\s/g, '') }
    setSending(true)
    setError(null)
    try {
      const method= await api.put<PaymentMethod>('/api/user/payment-method', body)
      setLoad({ state: 'ready', method })
      setCardNumber('')
      setExpiryMonth('')
      setExpiryYear('')
      setCvc('')
      setPhoneNumber('')
      onSaved?.()
    } catch (e) {
      setError(messageOf(e))
    } finally {
      setSending(false)
    }
  }

  async function remove() {
    setSending(true)
    setError(null)
    try {
      await api.del('/api/user/payment-method')
      setLoad({ state: 'ready', method: null })
    } catch (e) {
      setError(messageOf(e))
    } finally {
      setSending(false)
    }
  }

  if (load.state === 'loading') {
    return <p className="muted" role="status">A carregar o método de pagamento…</p>
  }
  if (load.state === 'error') {
    return <p className="form-error" role="alert">{load.message}</p>
  }

  const method= load.method
  return (
    <div className="form">
      {method ? (
        <section className="section" aria-label="Método atual">
          <p className="total-line">{method.label}</p>
          <p className="muted">Guardado em {dayAndTime(method.createdAt)}</p>
          <div className="actions">
            <button className="button danger" type="button" onClick={remove} disabled={sending}>Remover</button>
          </div>
        </section>
      ) : (
        <p className="notice">{intro ?? 'Ainda não tem método de pagamento. Precisa de um para reservar.'}</p>
      )}
      <form className="form" onSubmit={save}>
        {!intro && <h3>{method ? 'Substituir por outro método' : 'Adicionar método'}</h3>}
        <fieldset className="choice">
          <legend>Tipo</legend>
          <label><input type="radio" name="payment-type" checked={type === 'CARD'} onChange={() => setType('CARD')} />Cartão</label>
          <label><input type="radio" name="payment-type" checked={type === 'MB_WAY'} onChange={() => setType('MB_WAY')} />MB WAY</label>
        </fieldset>
        {type === 'CARD' ? (
          <>
            <label className="field">
              <span>Número do cartão</span>
              <input inputMode="numeric" autoComplete="cc-number" required value={cardNumber}
                     onChange={e => setCardNumber(e.target.value)} />
            </label>
            <div className="field-row">
              <label className="field">
                <span>Mês</span>
                <input inputMode="numeric" autoComplete="cc-exp-month" required maxLength={2} placeholder="MM"
                       value={expiryMonth} onChange={e => setExpiryMonth(e.target.value)} />
              </label>
              <label className="field">
                <span>Ano</span>
                <input inputMode="numeric" autoComplete="cc-exp-year" required maxLength={4} placeholder="AAAA"
                       value={expiryYear} onChange={e => setExpiryYear(e.target.value)} />
              </label>
              <label className="field">
                <span>CVC</span>
                <input inputMode="numeric" autoComplete="cc-csc" required maxLength={4}
                       value={cvc} onChange={e => setCvc(e.target.value)} />
              </label>
            </div>
          </>
        ) : (
          <label className="field">
            <span>Número de telemóvel</span>
            <input type="tel" inputMode="numeric" autoComplete="tel-national" required placeholder="9XX XXX XXX"
                   value={phoneNumber} onChange={e => setPhoneNumber(e.target.value)} />
          </label>
        )}
        <p className="hint">A PenedoMove guarda só a etiqueta do método (tipo e últimos algarismos), não o número completo.</p>
        {error && <p className="form-error" role="alert">{error}</p>}
        <button className="button primary" type="submit" disabled={sending}>
          {sending ? 'A guardar…' : submitLabel ?? (type === 'CARD' ? 'Guardar cartão' : 'Guardar MB WAY')}
        </button>
      </form>
    </div>
  )
}
