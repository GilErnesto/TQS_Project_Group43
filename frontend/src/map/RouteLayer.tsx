import L from 'leaflet'
import { useEffect } from 'react'
import { CircleMarker, Polyline, Tooltip, useMap, useMapEvents } from 'react-leaflet'
import type { SuggestedRoute } from '../api/types'
import { reducedMotion, type Point } from './motion'

const CASING: L.PathOptions= { color: '#FFFFFF', weight: 10, opacity: 0.95, lineCap: 'round', lineJoin: 'round' }
const LINE: L.PathOptions= { color: '#2B3A42', weight: 5, lineCap: 'round', lineJoin: 'round' }
const WIDE_MAP= 900

function FitRoute({ route }: { route: SuggestedRoute }) {
  const map= useMap()
  useEffect(() => {
    const size= map.getSize()
    const wide= size.x >= WIDE_MAP
    map.fitBounds(L.latLngBounds(route.path.map(point => [point.lat, point.lon])), {
      paddingTopLeft: wide ? [440, 80] : [32, 112],
      paddingBottomRight: wide ? [80, 80] : [32, size.y * 0.72],
      maxZoom: 16,
      animate: !reducedMotion(),
    })
  }, [route, map])
  return null
}

export function RouteLayer({ route }: { route: SuggestedRoute | null }) {
  if (!route || route.path.length < 2) {
    return null
  }
  const line= route.path.map((point): [number, number] => [point.lat, point.lon])
  return (
    <>
      <FitRoute route={route} />
      <Polyline positions={line} pathOptions={CASING} interactive={false} />
      <Polyline positions={line} pathOptions={LINE} interactive={false} />
      {route.pointsOfInterest.map(point => (
        <CircleMarker key={`${point.name}-${point.lat}-${point.lon}`} center={[point.lat, point.lon]}
                      radius={point.kind === 'VIEWPOINT' ? 9 : 7}
                      pathOptions={{ color: '#2B3A42', weight: 3, fillColor: '#FFFFFF', fillOpacity: 1 }}>
          <Tooltip direction="top" offset={[0, -8]}>{point.name}</Tooltip>
        </CircleMarker>
      ))}
    </>
  )
}

export function DestinationMarker({ point }: { point: Point | null }) {
  if (!point) {
    return null
  }
  return (
    <CircleMarker center={[point.lat, point.lon]} radius={9} interactive={false}
                  pathOptions={{ color: '#2B3A42', weight: 3, fillColor: '#F3C433', fillOpacity: 1 }}>
      <Tooltip permanent direction="top" offset={[0, -10]}>Destino</Tooltip>
    </CircleMarker>
  )
}

export function PickPoint({ active, onPick }: { active: boolean; onPick: (point: Point) => void }) {
  useMapEvents({
    click: event => {
      if (active) {
        onPick({ lat: event.latlng.lat, lon: event.latlng.lng })
      }
    },
  })
  return null
}
