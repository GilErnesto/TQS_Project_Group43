import { check, sleep } from 'k6';
import { DURATION, USERS, createUsers, get, pick, signedIn } from './lib.js';

const P95_MS= Number(__ENV.SEARCH_P95_MS || 300);

export const options= {
  scenarios: {
    search: { executor: 'constant-vus', vus: USERS, duration: DURATION },
  },
  thresholds: {
    'http_req_duration{name:search}': [`p(95)<${P95_MS}`],
    'http_req_failed{name:search}': ['rate<0.01'],
    checks: ['rate>0.99'],
  },
  noCookiesReset: true,
  setupTimeout: '300s',
};

const HUBS= ['HUB-01', 'HUB-02'];
const TYPES= ['E_BIKE', 'E_SCOOTER'];

export function setup() {
  return createUsers(USERS, false);
}

export default function (users) {
  signedIn(users);
  const res= get(`/api/user/vehicles/search?hubCode=${pick(HUBS)}&type=${pick(TYPES)}`, 'search');
  check(res, {
    'search answered 200': (r) => r.status === 200,
    'search returned a list': (r) => r.status === 200 && Array.isArray(r.json()),
  });
  sleep(1);
}
