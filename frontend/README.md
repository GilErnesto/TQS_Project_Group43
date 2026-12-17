# PenedoMove frontend

The web application of PenedoMove, for phone and desktop. The interface is in European Portuguese.

React 19, TypeScript, Vite, `react-router`, Leaflet (OpenStreetMap tiles) with `react-leaflet`. It talks to the backend over REST with the session cookie; write requests send the CSRF token from the `XSRF-TOKEN` cookie in the `X-XSRF-TOKEN` header.

## Run

```
npm ci
npm run dev
```

The dev server proxies the API to the backend on port 8080. The easiest way to have a backend is `docker compose up -d db mqtt` and the backend from the main README. With the whole compose stack the application is on http://localhost:5173.

| Script | What it does |
|---|---|
| `npm run dev` | Dev server with hot reload |
| `npm run build` | Type check (`tsc -b`) and production build |
| `npm run lint` | Oxlint, rules in `.oxlintrc.json` |
| `npm test` | Vitest with Testing Library |
| `npm run e2e` | Playwright, phone and desktop projects |

For the end-to-end tests run `npx playwright install chromium` once.

## Layout

Each role has its own area, guarded by `RequireRole` in `src/App.tsx`.

| Route | Folder | Role |
|---|---|---|
| `/` | `src/user/` | User: hub map, vehicles, bookings, trips, payments, history, notices |
| `/gestor/*` | `src/manager/` | Client manager: indicators, fleet, tickets, residents, users |
| `/tecnico` | `src/technician/` | Technician: inbox of faults and tickets, repair map |
| `/admin/*` | `src/admin/` | Admin: clients, hubs, vehicles, zones, accounts, tickets, live fleet map |
| `/entrar`, `/registo`, `/set-password` | `src/auth/` | Login, registration and the link to set a password |

Shared code: `src/api/` (the `fetch` wrapper, types that mirror the backend, `messages.ts`), `src/map/` (map layers shared by the areas) and `src/test/` (test helpers).

The login page has an "Entrar como" switch (`src/auth/RoleSwitch.tsx`) that fills in the demo user, manager and technician. The admin email is typed by hand.

## Errors from the backend

The backend answers errors as `{"message"}` in English. `src/api/messages.ts` translates them into Portuguese before they reach the screen, so every new error message the user can see needs an entry there, or English leaks into the interface.

## Tests

- Vitest tests sit next to the code (`*.test.ts` and `*.test.tsx`). The helper `fakeServer` in `src/test/http.ts` answers the requests of a component test; a request without a route fails with "No fake for METHOD /path".
- Playwright specs are in `e2e/` (one per area). They run against a fake backend built with `page.route`, so a new request in the application needs a fake in the specs. They also check that no screen scrolls sideways. Screenshots go to the folder in the `SHOTS` environment variable (default `test-results/shots`).
- Both run in the `frontend` and `e2e` jobs of `.github/workflows/quality.yml`.

## Design

Palette Granito (text), Xisto, Névoa, Giesta (yellow, hubs and the main action), Musgo (good battery) and red only for zones and errors. The font is Atkinson Hyperlegible Next. Mobile first (390 px), buttons of at least 44 px, and motion respects `prefers-reduced-motion`.
