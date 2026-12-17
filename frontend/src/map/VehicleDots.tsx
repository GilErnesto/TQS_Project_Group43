import { CircleMarker, Tooltip } from 'react-leaflet'
import type { VehicleState } from '../api/types'
import { stateName } from '../manager/labels'
import type { Point } from './motion'

export interface VehicleDot {
  code: string
  state: VehicleState
  position: Point
}

const GRANITO= '#2B3A42'
const BRANCO= '#FFFFFF'

export function VehicleDots({ vehicles, onSelect }: { vehicles: VehicleDot[]; onSelect?: (code: string) => void }) {
  return (
    <>
      {vehicles.map(vehicle => {
        const moving= vehicle.state === 'IN_USE'
        return (
          <CircleMarker
            key={vehicle.code}
            center={[vehicle.position.lat, vehicle.position.lon]}
            radius={moving ? 7 : 6}
            pathOptions={{
              className: moving ? 'vehicle-dot moving' : 'vehicle-dot',
              color: moving ? BRANCO : GRANITO,
              weight: 2,
              fillColor: moving ? GRANITO : BRANCO,
              fillOpacity: 1,
            }}
            eventHandlers={onSelect ? { click: () => onSelect(vehicle.code) } : undefined}
          >
            <Tooltip direction="top" offset={[0, -6]}>{`${vehicle.code}, ${stateName[vehicle.state].toLowerCase()}`}</Tooltip>
          </CircleMarker>
        )
      })}
    </>
  )
}
