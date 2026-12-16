import type { VehicleToRepair } from '../api/types'
import { clockTime, vehicleName } from '../user/format'
import { faultName, timeLeftText, urgencyClass, whoHasIt } from './labels'

interface Props {
  vehicles: VehicleToRepair[]
  selected: string | null
  me: string
  onSelect: (code: string) => void
}

export function Inbox({ vehicles, selected, me, onSelect }: Props) {
  if (vehicles.length === 0) {
    return <p className="section">Não há veículos avariados. Quando um veículo reportar uma avaria, aparece aqui.</p>
  }
  const faults= vehicles.filter(vehicle => !vehicle.ticket)
  const tickets= vehicles.filter(vehicle => vehicle.ticket)
    .sort((a, b) => (a.ticket?.timeLeft ?? 0) - (b.ticket?.timeLeft ?? 0))

  return (
    <>
      {faults.length > 0 && (
        <section className="inbox-group" aria-labelledby="faults-title">
          <h2 id="faults-title">Avarias sem ticket</h2>
          <ul className="inbox">
            {faults.map(vehicle => (
              <li key={vehicle.code}>
                <button type="button" className={`inbox-row ${urgencyClass(null)}`}
                        aria-current={vehicle.code === selected ? 'true' : undefined}
                        onClick={() => onSelect(vehicle.code)}>
                  <span className="inbox-line">
                    <strong className="num">{vehicle.code}</strong>
                    <span>{faultName(vehicle.faultCode)}</span>
                  </span>
                  <span className="muted">
                    {vehicleName[vehicle.type]}
                    {vehicle.lastReadingAt && <>, lida às <span className="num">{clockTime(vehicle.lastReadingAt)}</span></>}
                  </span>
                </button>
              </li>
            ))}
          </ul>
        </section>
      )}
      {tickets.length > 0 && (
        <section className="inbox-group" aria-labelledby="tickets-title">
          <h2 id="tickets-title">Tickets por prazo</h2>
          <ul className="inbox">
            {tickets.map(vehicle => vehicle.ticket && (
              <li key={vehicle.code}>
                <button type="button" className={`inbox-row ${urgencyClass(vehicle.ticket)}`}
                        aria-current={vehicle.code === selected ? 'true' : undefined}
                        onClick={() => onSelect(vehicle.code)}>
                  <span className="inbox-line">
                    <strong className="num">{vehicle.code}</strong>
                    <span>{faultName(vehicle.faultCode)}</span>
                  </span>
                  <span className="inbox-line">
                    <span className="due num">{timeLeftText(vehicle.ticket.timeLeft)}</span>
                    <span className="muted">{whoHasIt(vehicle.ticket, me)}</span>
                  </span>
                </button>
              </li>
            ))}
          </ul>
        </section>
      )}
    </>
  )
}
