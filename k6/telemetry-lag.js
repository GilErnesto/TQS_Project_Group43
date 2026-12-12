import { fail, sleep } from 'k6';
import { Counter, Trend } from 'k6/metrics';
import { DURATION, get, login } from './lib.js';

const P95_MS= Number(__ENV.TELEMETRY_P95_MS || 5000);
const MIN_READINGS_PER_SECOND= Number(__ENV.MIN_READINGS_PER_SECOND || 8);

const lag= new Trend('telemetry_lag_ms', true);
const seen= new Counter('telemetry_readings_seen');

export const options= {
  scenarios: {
    lag: { executor: 'constant-vus', vus: 1, duration: DURATION },
  },
  thresholds: {
    telemetry_lag_ms: [`p(95)<${P95_MS}`],
    telemetry_readings_seen: [`rate>=${MIN_READINGS_PER_SECOND}`],
    'http_req_failed{name:fleet}': ['rate<0.01'],
  },
  noCookiesReset: true,
};

const lastSeen= {};
let signedIn= false;

export function setup() {
  if (!__ENV.ADMIN_EMAIL || !__ENV.ADMIN_PASSWORD) {
    fail('ADMIN_EMAIL and ADMIN_PASSWORD are required');
  }
}

export default function () {
  if (!signedIn) {
    login(__ENV.ADMIN_EMAIL, __ENV.ADMIN_PASSWORD);
    signedIn= true;
  }
  const res= get('/api/admin/vehicles', 'fleet');
  const observedAt= Date.now();
  if (res.status === 200) {
    for (const vehicle of res.json()) {
      const before= lastSeen[vehicle.code];
      if (before !== undefined && before !== vehicle.lastReadingAt) {
        lag.add(observedAt - Date.parse(vehicle.lastReadingAt));
        seen.add(1);
      }
      lastSeen[vehicle.code]= vehicle.lastReadingAt;
    }
  }
  sleep(0.1);
}
