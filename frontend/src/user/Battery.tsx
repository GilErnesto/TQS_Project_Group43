export function Battery({ percent }: { percent: number }) {
  const level= percent >= 50 ? 'good' : 'low'
  return (
    <span className={`battery ${level}`}>
      <span className="battery-bar" aria-hidden="true"><span style={{ width: `${percent}%` }} /></span>
      <span className="num">{percent} %</span>
      <span className="visually-hidden">de bateria</span>
    </span>
  )
}
