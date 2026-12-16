import { CircleMarker, MapContainer, useMapEvents } from 'react-leaflet'
import { BaseLayers } from '../map/MapParts'
import type { Point } from '../map/motion'

function Clicks({ onPick }: { onPick: (point: Point) => void }) {
  useMapEvents({ click: event => onPick({ lat: Number(event.latlng.lat.toFixed(6)), lon: Number(event.latlng.lng.toFixed(6)) }) })
  return null
}

export function PickMap({ point, around, onPick }: { point: Point | null; around: Point; onPick: (point: Point) => void }) {
  const centre= point ?? around
  return (
    <MapContainer className="map pick-map" center={[centre.lat, centre.lon]} zoom={15} zoomControl={false} attributionControl={false}>
      <BaseLayers />
      <Clicks onPick={onPick} />
      {point && (
        <CircleMarker center={[point.lat, point.lon]} radius={10}
                      pathOptions={{ color: '#2B3A42', weight: 3, fillColor: '#F3C433', fillOpacity: 1 }} />
      )}
    </MapContainer>
  )
}
