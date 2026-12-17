import { useCallback, useEffect, useMemo, useRef, useState } from 'react'
import { useNavigate } from 'react-router'
import { ApiError, api, messageOf } from '../api/client'
import type { AvailableVehicle, Booking, Cancellation, Charge, HubOnMap, SuggestedRoute, Trip, Zone } from '../api/types'
import { LIVE_EVERY_MS, usePolling } from '../api/usePolling'
import { useAuth } from '../auth/session'
import { saveRoute, savedRoute, type ChosenRoute, type RouteKind } from './chosenRoute'
import { Drawer, type DrawerSection } from './Drawer'
import { nearestFirst } from './distance'
import { euros } from './format'
import { HistoryPanel } from './HistoryPanel'
import { HubMap, type Point } from './HubMap'
import { HubSheet } from './HubSheet'
import { NoticesPanel } from './NoticesPanel'
import { PaymentPanel } from './PaymentPanel'
import { ProfilePanel } from './ProfilePanel'
import { RecurringPanel } from './RecurringPanel'
import { RoutesPanel } from './RoutesPanel'
import { SettingsPanel } from './SettingsPanel'
import { BookingCard, Receipt, RouteCard, TripCard } from './StatusCards'

const CLOSE_UP_FROM_ZOOM= 13
const LOCATE_KEY= 'penedomove.locate-on-open'

type Hubs= { state: 'loading' } | { state: 'error'; message: string } | { state: 'ready'; hubs: HubOnMap[] }
type Routes= { vehicle: AvailableVehicle; destination: Point | null; picking: boolean }

function orNull<T>(request: Promise<T>): Promise<T | null> {
  return request.catch(e => {
    if (e instanceof ApiError && e.status === 404) {
      return null
    }
    throw e
  })
}

export function UserHome() {
  const { account, logout }= useAuth()
  const navigate= useNavigate()
  const menuRef= useRef<HTMLButtonElement>(null)
  const noticesRef= useRef<HTMLButtonElement>(null)
  const [hubs, setHubs]= useState<Hubs>({ state: 'loading' })
  const [zones, setZones]= useState<Zone[]>([])
  const [booking, setBooking]= useState<Booking | null>(null)
  const [trip, setTrip]= useState<Trip | null>(null)
  const [receipt, setReceipt]= useState<Trip | null>(null)
  const [charges, setCharges]= useState<Charge[]>([])
  const [noticesOpen, setNoticesOpen]= useState(false)
  const [notice, setNotice]= useState<string | null>(null)
  const [selected, setSelected]= useState<string | null>(null)
  const [routes, setRoutes]= useState<Routes | null>(null)
  const [chosen, setChosen]= useState<ChosenRoute | null>(savedRoute)
  const [zoom, setZoom]= useState(7)
  const [me, setMe]= useState<Point | null>(null)
  const [focus, setFocus]= useState<{ point: Point; at: number } | null>(null)
  const [locationError, setLocationError]= useState<string | null>(null)
  const [drawer, setDrawer]= useState<{ section: string | null } | null>(null)
  const [locateOnOpen, setLocateOnOpen]= useState(() => localStorage.getItem(LOCATE_KEY) === 'on')

  const loadHubs= useCallback(() => {
    api.get<HubOnMap[]>('/api/user/hubs/map')
      .then(list => setHubs({ state: 'ready', hubs: list }))
      .catch(e => setHubs(current => current.state === 'ready' ? current : { state: 'error', message: messageOf(e) }))
  }, [])

  const loadStatus= useCallback(() => {
    orNull(api.get<Booking>('/api/user/bookings/current')).then(setBooking).catch(() => undefined)
    orNull(api.get<Trip>('/api/user/trips/current')).then(setTrip).catch(() => undefined)
  }, [])

  const loadCharges= useCallback(() => {
    return api.get<Charge[]>('/api/user/charges').then(setCharges).catch(() => undefined)
  }, [])

  useEffect(() => {
    loadHubs()
    loadStatus()
    loadCharges()
    const timer= setInterval(() => {
      loadHubs()
      loadStatus()
      loadCharges()
    }, 60_000)
    return () => clearInterval(timer)
  }, [loadHubs, loadStatus, loadCharges])

  const refreshTrip= useCallback(() => {
    orNull(api.get<Trip>('/api/user/trips/current')).then(setTrip).catch(() => undefined)
  }, [])
  usePolling(refreshTrip, trip ? LIVE_EVERY_MS : null)

  const locate= useCallback(() => {
    if (!navigator.geolocation) {
      setLocationError('Este navegador não indica a localização.')
      return
    }
    navigator.geolocation.getCurrentPosition(
      position => {
        setMe({ lat: position.coords.latitude, lon: position.coords.longitude })
        setLocationError(null)
      },
      () => setLocationError('Não foi possível saber onde está. Autorize a localização no navegador e tente outra vez.'),
      { enableHighAccuracy: true, timeout: 10_000 },
    )
  }, [])

  useEffect(() => {
    if (localStorage.getItem(LOCATE_KEY) === 'on' && navigator.geolocation) {
      navigator.geolocation.getCurrentPosition(
        position => setMe({ lat: position.coords.latitude, lon: position.coords.longitude }),
        () => undefined,
      )
    }
  }, [])

  const hubList= useMemo(() => nearestFirst(hubs.state === 'ready' ? hubs.hubs : [], me), [hubs, me])
  const selectedHub= hubList.find(hub => hub.code === selected) ?? null
  const hubName= (code: string) => hubList.find(hub => hub.code === code)?.name ?? code
  const zoneClient= useMemo(() => {
    const code= trip?.startHubCode ?? booking?.hubCode ?? selected
    return hubList.find(hub => hub.code === code)?.clientId ?? null
  }, [trip, booking, selected, hubList])

  useEffect(() => {
    let current= true
    const query= zoneClient ? `?clientId=${encodeURIComponent(zoneClient)}` : ''
    api.get<Zone[]>(`/api/user/zones${query}`)
      .then(list => {
        if (current) setZones(list)
      })
      .catch(() => {
        if (current) setZones([])
      })
    return () => {
      current= false
    }
  }, [zoneClient])

  const setPicking= useCallback((picking: boolean) => {
    setRoutes(current => current && current.picking !== picking ? { ...current, picking } : current)
  }, [])

  function pickDestination(point: Point) {
    setRoutes(current => current && { ...current, destination: point, picking: false })
  }

  function keepRoute(next: ChosenRoute | null) {
    setChosen(next)
    saveRoute(next)
  }

  function chooseRoute(vehicle: AvailableVehicle, hubCode: string, route: SuggestedRoute | null, kind: RouteKind) {
    const destination= kind === 'fastest' ? routes?.destination ?? null : null
    keepRoute(route && { vehicleCode: vehicle.code, hubCode, kind, destination, route })
  }

  function openRoutes(vehicle: AvailableVehicle) {
    const destination= chosen?.vehicleCode === vehicle.code ? chosen.destination ?? null : null
    setRoutes({ vehicle, destination, picking: false })
  }

  function closeHub() {
    setSelected(null)
    setRoutes(null)
  }

  function select(code: string) {
    if (routes?.picking) {
      const hub= hubList.find(other => other.code === code)
      if (hub) {
        pickDestination({ lat: hub.lat, lon: hub.lon })
      }
      return
    }
    setSelected(code)
    setRoutes(null)
    setNotice(null)
    setReceipt(null)
  }

  function choose(code: string) {
    const hub= hubList.find(other => other.code === code)
    if (hub) {
      setFocus({ point: { lat: hub.lat, lon: hub.lon }, at: Date.now() })
    }
    select(code)
  }

  function booked(next: Booking) {
    setBooking(next)
    closeHub()
    loadHubs()
  }

  function started(next: Trip) {
    setTrip(next)
    setBooking(null)
    closeHub()
    setDrawer(null)
    loadHubs()
  }

  function cancelled(cancellation: Cancellation) {
    setBooking(null)
    setNotice(cancellation.fee > 0
      ? `Reserva cancelada. Foi cobrada a taxa de ${euros(cancellation.fee)}.`
      : 'Reserva cancelada sem custo.')
    loadHubs()
  }

  function ended(next: Trip) {
    setTrip(null)
    closeHub()
    loadHubs()
    loadCharges().finally(() => setReceipt(next))
  }

  function settled(paid: Charge) {
    setCharges(current => current.filter(charge => charge.id !== paid.id))
  }

  function payLater() {
    setReceipt(null)
    setNotice('Pode pagar mais tarde em Avisos. Até pagar, não pode reservar nem começar viagens.')
  }

  function closeNotices() {
    setNoticesOpen(false)
    noticesRef.current?.focus()
  }

  function changeLocateOnOpen(on: boolean) {
    localStorage.setItem(LOCATE_KEY, on ? 'on' : 'off')
    setLocateOnOpen(on)
    if (on) {
      locate()
    }
  }

  function closeDrawer() {
    setDrawer(null)
    menuRef.current?.focus()
  }

  async function leave() {
    keepRoute(null)
    await logout()
    navigate('/entrar', { replace: true })
  }

  const riding= trip?.vehicleCode ?? booking?.vehicleCode ?? null

  const bookingCard= booking && (
    <BookingCard booking={booking} hubName={hubName(booking.hubCode)} onStarted={started} onCancelled={cancelled} />
  )

  const sections: DrawerSection[]= account ? [
    { id: 'profile', title: 'Perfil', content: <ProfilePanel account={account} /> },
    {
      id: 'bookings',
      title: 'Reservas',
      content: bookingCard ?? <p className="section">Não tem reservas ativas. Toque num hub no mapa para reservar um veículo.</p>,
    },
    { id: 'recurring', title: 'Reservas semanais', content: <RecurringPanel /> },
    { id: 'history', title: 'Histórico', content: <HistoryPanel /> },
    { id: 'payments', title: 'Pagamentos', content: <PaymentPanel /> },
    {
      id: 'settings',
      title: 'Definições',
      content: <SettingsPanel locateOnOpen={locateOnOpen} onLocateOnOpen={changeLocateOnOpen} onLogout={leave} />,
    },
  ] : []

  return (
    <main className={routes?.picking ? 'user-home picking' : 'user-home'}>
      <h1 className="visually-hidden">Mapa de hubs</h1>
      <HubMap hubs={hubList} zones={zones} selected={selected} me={me} focus={focus} closeUp={zoom > CLOSE_UP_FROM_ZOOM}
              vehicle={trip?.vehiclePosition ? { code: trip.vehicleCode, position: trip.vehiclePosition } : null}
              route={chosen?.route ?? null} destination={routes?.destination ?? chosen?.destination ?? null}
              picking={routes?.picking ?? false}
              onPick={pickDestination} onSelect={select} onZoom={setZoom} />
      <div className="top-bar">
        <button ref={menuRef} className="button" type="button" aria-haspopup="dialog"
                onClick={() => setDrawer({ section: null })}>
          <span className="menu-glyph" aria-hidden="true"><span /><span /><span /></span>
          Menu
        </button>
        <button ref={noticesRef} className="button bell-button" type="button" aria-haspopup="dialog"
                aria-label={charges.length > 0 ? `Avisos, ${charges.length} por pagar` : 'Avisos'}
                onClick={() => setNoticesOpen(true)}>
          <svg className="bell-glyph" viewBox="0 0 24 24" width="22" height="22" aria-hidden="true" focusable="false">
            <path d="M6 16v-5a6 6 0 0 1 12 0v5l1.5 2h-15z" />
            <path d="M10 20.5a2 2 0 0 0 4 0" />
          </svg>
          {charges.length > 0 && <span className="count" aria-hidden="true">{charges.length}</span>}
        </button>
      </div>
      {zones.length > 0 && <p className="zone-legend">Circule dentro da linha vermelha</p>}
      {locationError && (
        <div className="map-message notice" role="alert">
          <p>{locationError}</p>
          <button className="button quiet" type="button" onClick={() => setLocationError(null)}>Fechar</button>
        </div>
      )}
      <div className="sheet">
        {notice && <p className="notice" role="status">{notice}</p>}
        {receipt && (
          <Receipt trip={receipt} charge={charges.find(charge => charge.tripId === receipt.id) ?? null}
                   onPaid={settled} onLater={payLater} onClose={() => setReceipt(null)} />
        )}
        {trip && <TripCard trip={trip} hubs={hubList} plannedHub={chosen?.route.endHubCode} onEnded={ended} />}
        {!trip && bookingCard}
        {selectedHub && !routes && (
          <HubSheet key={selectedHub.code} hub={selectedHub} me={me} busy={Boolean(booking || trip)} chosen={chosen}
                    onBooked={booked} onStarted={started} onClose={closeHub} onChoose={choose}
                    onRoutes={openRoutes} onClearRoute={() => keepRoute(null)} />
        )}
        {selectedHub && routes && (
          <RoutesPanel key={routes.vehicle.code} vehicle={routes.vehicle} hubCode={selectedHub.code}
                       destination={routes.destination} picking={routes.picking}
                       chosen={chosen?.vehicleCode === routes.vehicle.code ? chosen : null}
                       onChoose={(route, kind) => chooseRoute(routes.vehicle, selectedHub.code, route, kind)}
                       onPicking={setPicking} onClear={() => keepRoute(null)} onBack={() => setRoutes(null)} />
        )}
        {chosen && !routes && (riding || selectedHub?.code !== chosen.hubCode) && (
          <RouteCard chosen={chosen} riding={riding} onVehicle={() => select(chosen.hubCode)} onClear={() => keepRoute(null)} />
        )}
        {!selectedHub && !trip && !booking && !receipt && !chosen && <MapHint hubs={hubs} onRetry={loadHubs} />}
      </div>
      {drawer && <Drawer sections={sections} initial={drawer.section} onClose={closeDrawer} />}
      {noticesOpen && (
        <Drawer side="right" initial="notices" onClose={closeNotices}
                sections={[{ id: 'notices', title: 'Avisos', content: <NoticesPanel charges={charges} onPaid={settled} /> }]} />
      )}
    </main>
  )
}

function MapHint({ hubs, onRetry }: { hubs: Hubs; onRetry: () => void }) {
  if (hubs.state === 'loading') {
    return <p className="muted" role="status">A carregar os hubs…</p>
  }
  if (hubs.state === 'error') {
    return (
      <div className="form">
        <p className="form-error" role="alert">{hubs.message}</p>
        <div className="actions"><button className="button" type="button" onClick={onRetry}>Tentar outra vez</button></div>
      </div>
    )
  }
  if (hubs.hubs.length === 0) {
    return <p>Ainda não há hubs no mapa.</p>
  }
  return <p>Toque num hub amarelo para ver os veículos disponíveis e a bateria de cada um.</p>
}
