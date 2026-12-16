import http from 'k6/http';
import { check, sleep } from 'k6';
import { Counter } from 'k6/metrics';
import { DURATION, USERS, createUsers, get, pick, send, signedIn } from './lib.js';

const P95_MS= Number(__ENV.BOOKING_P95_MS || 500);
const TWO_HOURS= 2 * 60 * 60 * 1000;

const booked= new Counter('bookings_made');
const taken= new Counter('bookings_refused_taken');
const nothingFree= new Counter('iterations_without_vehicle');

export const options= {
  scenarios: {
    booking: { executor: 'constant-vus', vus: USERS, duration: DURATION },
  },
  thresholds: {
    'http_req_duration{name:book}': [`p(95)<${P95_MS}`],
    'http_req_failed{name:book}': ['rate<0.01'],
    checks: ['rate>0.99'],
  },
  noCookiesReset: true,
  setupTimeout: '300s',
};

export function setup() {
  return createUsers(USERS, true);
}

function dropLeftoverBooking() {
  send('DELETE', '/api/user/bookings/current', undefined, 'cancel-leftover', {
    responseCallback: http.expectedStatuses(200, 404),
  });
}

export default function (users) {
  signedIn(users, dropLeftoverBooking);

  const hubs= get('/api/user/vehicles/search', 'browse').json();
  const codes= hubs.flatMap((hub) => hub.vehicles.map((vehicle) => vehicle.code));
  if (codes.length === 0) {
    nothingFree.add(1);
    sleep(1);
    return;
  }

  const startAt= new Date(Date.now() + TWO_HOURS).toISOString();
  const res= send('POST', '/api/user/bookings', { vehicleCode: pick(codes), startAt }, 'book', {
    responseCallback: http.expectedStatuses(201, 409),
  });
  check(res, { 'booked, or refused because taken': (r) => r.status === 201 || r.status === 409 });

  if (res.status === 201) {
    booked.add(1);
    const cancelled= send('DELETE', '/api/user/bookings/current', undefined, 'cancel');
    check(cancelled, { 'cancelled for free': (r) => r.status === 200 });
  } else {
    taken.add(1);
  }
  sleep(1);
}
