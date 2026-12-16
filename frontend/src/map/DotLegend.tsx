export function DotLegend({ still }: { still: string }) {
  return (
    <ul className="dot-legend" aria-label="Pontos no mapa">
      <li><span className="dot moving" aria-hidden="true" />Em viagem</li>
      <li><span className="dot" aria-hidden="true" />{still}</li>
      <li className="muted">O mapa atualiza-se a cada 5 segundos.</li>
    </ul>
  )
}
