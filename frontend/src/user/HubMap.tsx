import L from 'leaflet'
import { useEffect, useMemo, useRef } from 'react'
import { AttributionControl, CircleMarker, GeoJSON, MapContainer, Marker, TileLayer, ZoomControl, useMap } from 'react-leaflet'
import type { HubOnMap, Zone } from '../api/types'
import { pebbleSvg } from './pebbleSvg'

export interface Point {
  lat: number
  lon: number
}

interface Props {
  hubs: HubOnMap[]
  zones: Zone[]
  selected: string | null
  me: Point | null
  focus: { point: Point; at: number } | null
  showZones: boolean
  onSelect: (code: string) => void
  onZoom: (zoom: number) => void
}

const PORTUGAL: [number, number]= [39.6, -8.0]
const ZONE_STYLE: L.PathOptions= { color: '#B81F33', weight: 3, dashArray: '10 6', fillColor: '#B81F33', fillOpacity: 0.04 }

function total(hub: HubOnMap): number {
  return hub.available.E_BIKE + hub.available.E_SCOOTER
}

function reducedMotion(): boolean {
  return window.matchMedia?.('(prefers-reduced-motion: reduce)').matches ?? false
}

function FitHubs({ hubs }: { hubs: HubOnMap[] }) {
  const map= useMap()
  const done= useRef(false)
  useEffect(() => {
    if (done.current || hubs.length === 0) {
      return
    }
    done.current= true
    map.fitBounds(L.latLngBounds(hubs.map(hub => [hub.lat, hub.lon])), { padding: [64, 64], maxZoom: 15 })
  }, [hubs, map])
  return null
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

function Focus({ focus }: { focus: Props['focus'] }) {
  const map= useMap()
  useEffect(() => {
    if (!focus) {
      return
    }
    const target: [number, number]= [focus.point.lat, focus.point.lon]
    const zoom= Math.max(map.getZoom(), 15)
    if (reducedMotion()) {
      map.setView(target, zoom)
    } else {
      map.flyTo(target, zoom, { duration: 0.6 })
    }
  }, [focus, map])
  return null
}

function KeepSelectedVisible({ hub }: { hub: HubOnMap | undefined }) {
  const map= useMap()
  useEffect(() => {
    if (!hub) {
      return
    }
    const size= map.getSize()
    const point= map.latLngToContainerPoint([hub.lat, hub.lon])
    const wide= size.x >= 900
    const target= wide
      ? { x: Math.max(point.x, 420 + (size.x - 420) / 2), y: point.y }
      : { x: size.x / 2, y: size.y * 0.25 }
    if (Math.abs(point.x - target.x) > 4 || Math.abs(point.y - target.y) > 4) {
      map.panBy([point.x - target.x, point.y - target.y], { animate: !reducedMotion() })
    }
  }, [hub, map])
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
  const label= `${hub.name}: ${count === 1 ? '1 veículo disponível' : `${count} veículos disponíveis`}`

  return (
    <Marker position={[hub.lat, hub.lon]} icon={icon} title={label} alt={label} keyboard
            zIndexOffset={selected ? 1000 : 0} eventHandlers={{ click: () => onSelect(hub.code) }} />
  )
}

export function HubMap({ hubs, zones, selected, me, focus, showZones, onSelect, onZoom }: Props) {
  return (
    <MapContainer className="map" center={PORTUGAL} zoom={7} zoomControl={false} attributionControl={false}>
      <TileLayer
        url="https://tile.openstreetmap.org/{z}/{x}/{y}.png"
        attribution='&copy; <a href="https://www.openstreetmap.org/copyright">OpenStreetMap</a>'
        maxZoom={19}
      />
      <AttributionControl position="topright" />
      <ZoomControl position="topright" zoomInTitle="Aproximar" zoomOutTitle="Afastar" />
      <ZoomWatcher onZoom={onZoom} />
      <FitHubs hubs={hubs} />
      <Focus focus={focus} />
      <KeepSelectedVisible hub={hubs.find(hub => hub.code === selected)} />
      {showZones && zones.map(zone => <GeoJSON key={zone.id} data={zone.area} style={ZONE_STYLE} interactive={false} />)}
      {hubs.map(hub => (
        <HubMarker key={hub.code} hub={hub} selected={hub.code === selected} onSelect={onSelect} />
      ))}
      {me && (
        <CircleMarker center={[me.lat, me.lon]} radius={9} interactive={false}
                      pathOptions={{ color: '#FFFFFF', weight: 3, fillColor: '#2B3A42', fillOpacity: 1 }} />
      )}
    </MapContainer>
  )
}
