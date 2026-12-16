import http from 'k6/http';
import { check, fail } from 'k6';

export const BASE_URL= __ENV.BASE_URL || 'http://localhost:8080';
export const USERS= Number(__ENV.USERS || 50);
export const DURATION= __ENV.DURATION || '1m';

const HEADERS= { 'Content-Type': 'application/json' };

function writeHeaders() {
  const token= http.cookieJar().cookiesForURL(BASE_URL)['XSRF-TOKEN'];
  return token && token.length > 0 ? { ...HEADERS, 'X-XSRF-TOKEN': token[0] } : HEADERS;
}

function params(name, extra) {
  return { tags: { name }, ...extra };
}

export function get(path, name, extra) {
  return http.get(`${BASE_URL}${path}`, params(name, extra));
}

export function send(method, path, body, name, extra) {
  const options= params(name, { headers: writeHeaders(), ...extra });
  return http.request(method, `${BASE_URL}${path}`, body === undefined ? null : JSON.stringify(body), options);
}

export function prime() {
  get('/api/clients', 'prime');
}

export function register(email, password) {
  prime();
  const res= send('POST', '/api/accounts', { name: 'Carga k6', email, password, acceptedTerms: true }, 'register');
  if (!check(res, { 'account created': (r) => r.status === 201 })) {
    fail(`registration of ${email} answered ${res.status}`);
  }
}

export function login(email, password) {
  prime();
  const res= send('POST', '/api/auth/login', { email, password }, 'login');
  if (!check(res, { 'login accepted': (r) => r.status === 200 })) {
    fail(`login of ${email} answered ${res.status}`);
  }
}

export function addCard() {
  const res= send('PUT', '/api/user/payment-method', {
    type: 'CARD',
    cardNumber: '4242424242424242',
    expiryMonth: '12',
    expiryYear: '2035',
    cvc: '123',
  }, 'payment-method');
  if (!check(res, { 'card saved': (r) => r.status === 200 || r.status === 201 })) {
    fail(`saving the card answered ${res.status}`);
  }
}

export function createUsers(count, withCard) {
  const run= `${Date.now().toString(36)}`;
  const users= [];
  for (let i= 0; i < count; i++) {
    const user= { email: `k6-${run}-${i}@load.test`, password: `k6-${run}-pass` };
    register(user.email, user.password);
    if (withCard) {
      login(user.email, user.password);
      addCard();
    }
    users.push(user);
  }
  return users;
}

let session= null;

export function signedIn(users, afterLogin) {
  const user= users[(__VU - 1) % users.length];
  if (session !== user.email) {
    login(user.email, user.password);
    session= user.email;
    if (afterLogin) {
      afterLogin();
    }
  }
}

export function pick(list) {
  return list[Math.floor(Math.random() * list.length)];
}
