interface Props {
  locateOnOpen: boolean
  onLocateOnOpen: (on: boolean) => void
  onLogout: () => void
}

export function SettingsPanel({ locateOnOpen, onLocateOnOpen, onLogout }: Props) {
  return (
    <div className="form">
      <section className="section" aria-labelledby="location-title">
        <h3 id="location-title">Localização</h3>
        <label className="check">
          <input type="checkbox" checked={locateOnOpen} onChange={e => onLocateOnOpen(e.target.checked)} />
          Mostrar onde estou ao abrir o mapa
        </label>
        <p className="hint">A posição fica só neste dispositivo e serve para ver onde está no mapa.</p>
      </section>
      <button className="button" type="button" onClick={onLogout}>Terminar sessão</button>
    </div>
  )
}
