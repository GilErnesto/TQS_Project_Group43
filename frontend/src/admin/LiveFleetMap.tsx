import { MapContainer } from 'react-leaflet'
import { useNavigate } from 'react-router'
import { BaseLayers, FitPoints } from '../map/MapParts'
import { VehicleDots, type VehicleDot } from '../map/VehicleDots'

const PORTUGAL: [number, number]= [39.6, -8.0]

export function LiveFleetMap({ vehicles }: { vehicles: VehicleDot[] }) {
  const navigate= useNavigate()
  return (
    <MapContainer className="map fleet-map" center={PORTUGAL} zoom={7} zoomControl={false} attributionControl={false}>
      <BaseLayers />
      <FitPoints points={vehicles.map(vehicle => vehicle.position)} />
      <VehicleDots vehicles={vehicles} onSelect={code => navigate(`/admin/frota/${code}`)} />
    </MapContainer>
  )
}
