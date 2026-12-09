import { useCallback, useEffect, useState } from 'react'
import { api, messageOf } from '../api/client'
import type { OrganisationUser } from '../api/types'

type Load= { state: 'loading' } | { state: 'error'; message: string } | { state: 'ready'; users: OrganisationUser[] }

function People({ id, title, people, empty }: { id: string; title: string; people: OrganisationUser[]; empty: string }) {
  return (
    <section aria-labelledby={id} className="report-block">
      <h2 id={id}>{title}</h2>
      {people.length === 0 ? <p>{empty}</p> : (
        <ul className="rows">
          {people.map(person => (
            <li key={person.id}>
              <span className="row-main">{person.name}</span>
              <span className="muted">{person.email}</span>
            </li>
          ))}
        </ul>
      )}
    </section>
  )
}

export function Users() {
  const [load, setLoad]= useState<Load>({ state: 'loading' })

  const fetchAll= useCallback(() => {
    api.get<OrganisationUser[]>('/api/client/users')
      .then(users => setLoad({ state: 'ready', users }))
      .catch(e => setLoad({ state: 'error', message: messageOf(e) }))
  }, [])

  useEffect(fetchAll, [fetchAll])

  if (load.state === 'loading') {
    return <p className="muted" role="status">A carregar os utilizadores…</p>
  }
  if (load.state === 'error') {
    return (
      <div className="form">
        <p className="form-error" role="alert">{load.message}</p>
        <div className="actions">
          <button className="button" type="button" onClick={() => { setLoad({ state: 'loading' }); fetchAll() }}>Tentar outra vez</button>
        </div>
      </div>
    )
  }

  return (
    <div className="residents">
      <p className="muted">Quem gere esta organização e quem usa os veículos com as regras de residente.</p>
      <People id="managers-title" title="Gestores" empty="Não há gestores ativos."
              people={load.users.filter(user => user.role === 'CLIENT_MANAGER')} />
      <People id="residents-title" title="Residentes aprovados"
              empty="Ainda não há residentes aprovados. Os pedidos chegam em Residentes."
              people={load.users.filter(user => user.role === 'USER')} />
    </div>
  )
}
