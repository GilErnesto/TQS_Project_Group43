import type { SentEmail } from '../api/types'
import { Loading } from './parts'
import { useResource } from './useResource'

export function InviteLink({ email }: { email: string }) {
  const emails= useResource<SentEmail[]>(`/api/admin/sent-emails?to=${encodeURIComponent(email)}`)
  const link= emails.resource.state === 'ready' ? emails.resource.data[0]?.link ?? null : null

  return (
    <section className="panel form" aria-label="Ligação para definir a palavra-passe">
      <h3>Ligação enviada a {email}</h3>
      <p className="hint">O email é simulado: nenhum servidor de email o entrega. Copie a ligação e envie-a à pessoa. Funciona uma vez e vale 24 horas.</p>
      <Loading resource={emails.resource} what="o email enviado" onRetry={emails.reload}>
        {link ? (
          <>
            <label className="field">
              Ligação
              <input readOnly value={link} onFocus={event => event.currentTarget.select()} />
            </label>
            <div className="actions">
              <a className="button primary" href={link} target="_blank" rel="noreferrer">Abrir ligação</a>
            </div>
          </>
        ) : (
          <p>Este email não traz nenhuma ligação.</p>
        )}
      </Loading>
    </section>
  )
}
