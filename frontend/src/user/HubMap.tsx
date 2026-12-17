import L from 'leaflet'
import { useEffect, useMemo } from 'react'
import { CircleMarker, GeoJSON, MapContainer, Marker, Tooltip, useMap } from 'react-leaflet'
import type { HubOnMap, SuggestedRoute, Zone } from '../api/types'
import { BaseLayers, FitPoints, FlyTo, KeepVisible } from '../map/MapParts'
import type { Point } from '../map/motion'
import { DestinationMarker, PickPoint, RouteLayer } from '../map/RouteLayer'
import { hubLabel } from './format'
import { pebbleSvg } from './pebbleSvg'

export type { Point } from '../map/motion'

interface Props {
  hubs: HubOnMap[]
  zones: Zone[]
  selected: string | null
  me: Point | null
  vehicle: { code: string; position: Point } | null
  focus: { point: Point; at: number } | null
  closeUp: boolean
  route: SuggestedRoute | null
  destination: Point | null
  picking: boolean
  onPick: (point: Point) => void
  onSelect: (code: string) => void
  onZoom: (zoom: number) => void
}

const PORTUGAL: [number, number]= [39.6, -8.0]
const ZONE_STYLE: L.PathOptions= { color: '#B81F33', weight: 3, dashArray: '10 6', fillColor: '#B81F33', fillOpacity: 0.04 }
const ZONE_STYLE_CLOSE_UP: L.PathOptions= { ...ZONE_STYLE, weight: 1.5, opacity: 0.5 }

function total(hub: HubOnMap): number {
  return hub.available.E_BIKE + hub.available.E_SCOOTER
}

function ZoomWatcher({ onZoom }: { onZoom: (zoom: number) => void }) {
  const map= useMap()
  useEffect(() => {
    const report= () => onZoom(map.getZoom())
    map.on('zoomend', report)
    report()
    return () => {
      map.off('zoomend', report)
    }
  }, [map, onZoom])
  return null
}

function HubMarker({ hub, selected, onSelect }: { hub: HubOnMap; selected: boolean; onSelect: (code: string) => void }) {
  const count= total(hub)
  const size= selected ? 56 : 44
  const icon= useMemo(() => L.divIcon({
    html: pebbleSvg(size, String(count), selected, count === 0),
    className: 'hub-marker',
    iconSize: [size, size],
    iconAnchor: [size / 2, size / 2],
  }), [count, selected, size])
  const label= hubLabel(hub)

  return (
    <Marker position={[hub.lat, hub.lon]} icon={icon} title={label} alt={label} keyboard
            zIndexOffset={selected ? 1000 : 0} eventHandlers={{ click: () => onSelect(hub.code) }} />
  )
}

export function HubMap({ hubs, zones, selected, me, vehicle, focus, closeUp, route, destination, picking, onPick,
                        onSelect, onZoom }: Props) {
  return (
    <MapContainer className="map" center={PORTUGAL} zoom={7} zoomControl={false} attributionControl={false}>
      <BaseLayers />
      <ZoomWatcher onZoom={onZoom} />
      <FitPoints points={hubs} skip={route !== null} />
      <FlyTo focus={focus} />
      <KeepVisible point={hubs.find(hub => hub.code === selected)} />
      {zones.map(zone => <GeoJSON key={zone.id} data={zone.area} style={closeUp ? ZONE_STYLE_CLOSE_UP : ZONE_STYLE} interactive={false} />)}
      <PickPoint active={picking} onPick={onPick} />
      <RouteLayer route={route} />
      <DestinationMarker point={destination} />
      {hubs.map(hub => (
        <HubMarker key={hub.code} hub={hub} selected={hub.code === selected} onSelect={onSelect} />
      ))}
      {me && (
        <CircleMarker center={[me.lat, me.lon]} radius={9} interactive={false}
                      pathOptions={{ color: '#FFFFFF', weight: 3, fillColor: '#2B3A42', fillOpacity: 1 }} />
      )}
      {vehicle && (
        <CircleMarker center={[vehicle.position.lat, vehicle.position.lon]} radius={10} interactive={false}
                      pathOptions={{ className: 'own-vehicle', color: '#F3C433', weight: 4, fillColor: '#2B3A42', fillOpacity: 1 }}>
          <Tooltip permanent direction="top" offset={[0, -10]}>{`O seu veículo ${vehicle.code}`}</Tooltip>
        </CircleMarker>
      )}
    </MapContainer>
  )
}
