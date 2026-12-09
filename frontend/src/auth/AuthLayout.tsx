import type { ReactNode } from 'react'
import { Pebble } from '../user/Pebble'

export function AuthLayout({ title, corner, children }: { title: string; corner?: ReactNode; children: ReactNode }) {
  return (
    <main className="auth">
      {corner && <div className="auth-corner">{corner}</div>}
      <div className="auth-brand">
        <Pebble size={56} label="" />
        <p className="auth-wordmark">PenedoMove</p>
      </div>
      <section className="auth-card" aria-labelledby="auth-title">
        <h1 id="auth-title">{title}</h1>
        {children}
      </section>
    </main>
  )
}
