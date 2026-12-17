import L from 'leaflet'
import { useEffect, useRef } from 'react'
import { AttributionControl, TileLayer, ZoomControl, useMap } from 'react-leaflet'
import { reducedMotion, type Point } from './motion'

export function BaseLayers() {
  return (
    <>
      <TileLayer
        url="https://tile.openstreetmap.org/{z}/{x}/{y}.png"
        attribution='&copy; <a href="https://www.openstreetmap.org/copyright">OpenStreetMap</a>'
        maxZoom={19}
      />
      <AttributionControl position="topright" />
      <ZoomControl position="topright" zoomInTitle="Aproximar" zoomOutTitle="Afastar" />
    </>
  )
}

export function FitPoints({ points, skip= false }: { points: Point[]; skip?: boolean }) {
  const map= useMap()
  const done= useRef(false)
  useEffect(() => {
    if (done.current || points.length === 0) {
      return
    }
    done.current= true
    if (skip) {
      return
    }
    map.fitBounds(L.latLngBounds(points.map(point => [point.lat, point.lon])), { padding: [64, 64], maxZoom: 15 })
  }, [points, skip, map])
  return null
}

export function FlyTo({ focus }: { focus: { point: Point; at: number } | null }) {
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

export function KeepVisible({ point }: { point: Point | undefined }) {
  const map= useMap()
  const lat= point?.lat
  const lon= point?.lon
  useEffect(() => {
    if (lat === undefined || lon === undefined) {
      return
    }
    const size= map.getSize()
    const at= map.latLngToContainerPoint([lat, lon])
    const target= size.x >= 900
      ? { x: Math.max(at.x, 420 + (size.x - 420) / 2), y: at.y }
      : { x: size.x / 2, y: size.y * 0.25 }
    if (Math.abs(at.x - target.x) > 4 || Math.abs(at.y - target.y) > 4) {
      map.panBy([at.x - target.x, at.y - target.y], { animate: !reducedMotion() })
    }
  }, [lat, lon, map])
  return null
}
