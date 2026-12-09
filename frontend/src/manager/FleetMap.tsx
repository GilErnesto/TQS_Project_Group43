import L from 'leaflet'
import { useMemo } from 'react'
import { MapContainer, Marker } from 'react-leaflet'
import type { ClientHub } from '../api/types'
import { BaseLayers, FitPoints } from '../map/MapParts'
import { pebbleSvg } from '../user/pebbleSvg'

const PORTUGAL: [number, number]= [39.6, -8.0]

function HubMarker({ hub, selected, onSelect }: { hub: ClientHub; selected: boolean; onSelect: (code: string) => void }) {
  const size= selected ? 56 : 44
  const icon= useMemo(() => L.divIcon({
    html: pebbleSvg(size, String(hub.vehicles), selected, hub.vehicles === 0),
    className: 'hub-marker',
    iconSize: [size, size],
    iconAnchor: [size / 2, size / 2],
  }), [hub.vehicles, selected, size])
  const label= `${hub.name}: ${hub.vehicles === 1 ? '1 veículo' : `${hub.vehicles} veículos`}`

  return (
    <Marker position={[hub.location.lat, hub.location.lon]} icon={icon} title={label} alt={label} keyboard
            zIndexOffset={selected ? 1000 : 0} eventHandlers={{ click: () => onSelect(hub.code) }} />
  )
}

export function FleetMap({ hubs, selected, onSelect }: { hubs: ClientHub[]; selected: string | null; onSelect: (code: string) => void }) {
  const points= hubs.map(hub => hub.location)
  return (
    <MapContainer className="map fleet-map" center={PORTUGAL} zoom={7} zoomControl={false} attributionControl={false}>
      <BaseLayers />
      <FitPoints points={points} />
      {hubs.map(hub => <HubMarker key={hub.code} hub={hub} selected={hub.code === selected} onSelect={onSelect} />)}
    </MapContainer>
  )
}
