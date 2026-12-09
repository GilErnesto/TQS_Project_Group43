import L from 'leaflet'
import { useMemo } from 'react'
import { MapContainer, Marker } from 'react-leaflet'
import type { VehicleToRepair } from '../api/types'
import { BaseLayers, FitPoints, KeepVisible } from '../map/MapParts'
import type { Point } from '../map/motion'
import { faultName, markerLabel, timeLeftText, urgencyClass } from './labels'

interface Props {
  vehicles: VehicleToRepair[]
  selected: string | null
  onSelect: (code: string) => void
}

type Located= VehicleToRepair & Point

const PORTUGAL: [number, number]= [39.6, -8.0]

function escaped(text: string): string {
  return text.replace(/&/g, '&amp;').replace(/</g, '&lt;')
}

function located(vehicle: VehicleToRepair): vehicle is Located {
  return vehicle.lat !== null && vehicle.lon !== null
}

function RepairMarker({ vehicle, selected, onSelect }: { vehicle: Located; selected: boolean; onSelect: (code: string) => void }) {
  const label= markerLabel(vehicle)
  const kind= urgencyClass(vehicle.ticket)
  const icon= useMemo(() => L.divIcon({
    html: `<span class="repair-tag ${kind}${selected ? ' selected' : ''}">${escaped(label)}</span>`,
    className: 'repair-marker',
    iconSize: [64, 44],
    iconAnchor: [32, 22],
  }), [kind, label, selected])
  const state= vehicle.ticket ? timeLeftText(vehicle.ticket.timeLeft) : 'sem ticket'
  const title= `${vehicle.code}: ${faultName(vehicle.faultCode)}, ${state}`

  return (
    <Marker position={[vehicle.lat, vehicle.lon]} icon={icon} title={title} alt={title} keyboard
            zIndexOffset={selected ? 1000 : 0} eventHandlers={{ click: () => onSelect(vehicle.code) }} />
  )
}

export function RepairMap({ vehicles, selected, onSelect }: Props) {
  const onMap= vehicles.filter(located)
  return (
    <MapContainer className="map" center={PORTUGAL} zoom={7} zoomControl={false} attributionControl={false}>
      <BaseLayers />
      <FitPoints points={onMap} />
      <KeepVisible point={onMap.find(vehicle => vehicle.code === selected)} />
      {onMap.map(vehicle => (
        <RepairMarker key={vehicle.code} vehicle={vehicle} selected={vehicle.code === selected} onSelect={onSelect} />
      ))}
    </MapContainer>
  )
}
