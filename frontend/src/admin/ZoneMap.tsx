import type L from 'leaflet'
import { CircleMarker, GeoJSON, MapContainer, Polygon, Polyline, useMapEvents } from 'react-leaflet'
import type { Zone, ZoneAlertView } from '../api/types'
import { BaseLayers, FitPoints } from '../map/MapParts'
import type { Point } from '../map/motion'
import { VILA_POUCA } from './zoneDrawing'

const ZONE_STYLE: L.PathOptions= { color: '#B81F33', weight: 3, dashArray: '10 6', fillColor: '#B81F33', fillOpacity: 0.04 }
const DRAFT_STYLE: L.PathOptions= { color: '#2B3A42', weight: 3, fillColor: '#F3C433', fillOpacity: 0.25 }

function cornersOf(zone: Zone): Point[] {
  const polygons= zone.area.type === 'Polygon' ? [zone.area.coordinates] : zone.area.coordinates
  return polygons.flatMap(polygon => polygon[0].map(([lon, lat]) => ({ lat, lon })))
}

function Clicks({ onPick }: { onPick: ((point: Point) => void) | null }) {
  useMapEvents({
    click: event => onPick?.({ lat: Number(event.latlng.lat.toFixed(5)), lon: Number(event.latlng.lng.toFixed(5)) }),
  })
  return null
}

export function ZoneMap({ zones, alerts, draft, onPick }: {
  zones: Zone[]
  alerts: ZoneAlertView[]
  draft: Point[]
  onPick: ((point: Point) => void) | null
}) {
  const points= [...zones.flatMap(cornersOf), ...alerts.map(alert => alert.position)]
  const line= draft.map(point => [point.lat, point.lon] as [number, number])

  return (
    <MapContainer className={onPick ? 'map zone-map drawing' : 'map zone-map'} center={[VILA_POUCA.lat, VILA_POUCA.lon]} zoom={11}
                  zoomControl={false} attributionControl={false}>
      <BaseLayers />
      <FitPoints points={points} />
      <Clicks onPick={onPick} />
      {zones.map(zone => <GeoJSON key={zone.id} data={zone.area} style={ZONE_STYLE} interactive={false} />)}
      {alerts.map(alert => (
        <CircleMarker key={alert.id} center={[alert.position.lat, alert.position.lon]} radius={9}
                      pathOptions={{ color: '#FFFFFF', weight: 3, fillColor: '#B81F33', fillOpacity: 1 }} />
      ))}
      {line.length >= 3 ? <Polygon positions={line} pathOptions={DRAFT_STYLE} /> : line.length === 2 && <Polyline positions={line} pathOptions={DRAFT_STYLE} />}
      {line.map(([lat, lon], index) => (
        <CircleMarker key={`${lat}-${lon}-${index}`} center={[lat, lon]} radius={6}
                      pathOptions={{ color: '#2B3A42', weight: 2, fillColor: '#F3C433', fillOpacity: 1 }} />
      ))}
    </MapContainer>
  )
}
