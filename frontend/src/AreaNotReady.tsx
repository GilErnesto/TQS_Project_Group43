import { useNavigate } from 'react-router'
import { useAuth } from './auth/session'

export function AreaNotReady({ area }: { area: string }) {
  const { account, logout }= useAuth()
  const navigate= useNavigate()

  async function leave() {
    await logout()
    navigate('/entrar', { replace: true })
  }

  return (
    <main className="placeholder">
      <h1>Olá, {account?.name}</h1>
      <p>A área de {area} ainda não está disponível.</p>
      <div className="actions">
        <button className="button" type="button" onClick={leave}>Terminar sessão</button>
      </div>
    </main>
  )
}
