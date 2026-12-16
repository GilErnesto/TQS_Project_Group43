export type DemoRole= 'USER' | 'CLIENT_MANAGER' | 'TECHNICIAN' | 'ADMIN'

const DEMO_PASSWORD= 'penedomove-demo'

const ROLES: { role: DemoRole; label: string; email: string }[]= [
  { role: 'USER', label: 'Utilizador', email: 'utilizador@demo.penedomove.pt' },
  { role: 'CLIENT_MANAGER', label: 'Gestor', email: 'gestor@demo.penedomove.pt' },
  { role: 'TECHNICIAN', label: 'Técnico', email: 'tecnico@demo.penedomove.pt' },
  { role: 'ADMIN', label: 'Admin', email: '' },
]

export function RoleSwitch({ value, onChange }: {
  value: DemoRole | null
  onChange: (role: DemoRole, account: { email: string; password: string }) => void
}) {
  return (
    <fieldset className="role-switch">
      <legend>Entrar como</legend>
      <div className="role-track">
        {ROLES.map(entry => (
          <label key={entry.role}>
            <input type="radio" name="demo-role" checked={value === entry.role} onChange={() => onChange(entry.role, { email: entry.email, password: entry.email ? DEMO_PASSWORD : '' })} />
            {entry.label}
          </label>
        ))}
      </div>
    </fieldset>
  )
}
