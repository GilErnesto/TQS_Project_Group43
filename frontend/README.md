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
- Playwright specs are in `e2e/` (one per area). They run against a fake backend built with `page.route`, so a new request in the application needs a fake in the specs. They also check that no screen scrolls sideways, and each area has an accessibility scan with axe (`@axe-core/playwright`), which includes colour contrast. Screenshots go to the folder in the `SHOTS` environment variable (default `test-results/shots`).
- Both run in the `frontend` and `e2e` jobs of `.github/workflows/quality.yml`.

## Design

Mountain palette, forest green and earth brown, with the tokens in `:root` of `src/index.css`:

| Token | Colour | Use |
|---|---|---|
| Granito | `#24402F` | Text, borders, dark map fills |
| Musgo | `#2A7352` | Everything clickable that is a main action (the primary button, the hub pebbles), good battery, on time |
| Terra | `#7A5233` | Brown, only for what is not clicked: low battery and due soon text, the outline when drawing a zone |
| Areia | `#E6D3AE` | Light brown highlight with dark text: selected choice, booking card, counters |
| Xisto | `#5C4B3A` | Secondary text |
| Névoa | `#EEF3EF` | Page background |
| Red | `#B81F33` | Only zones and errors |

The highlights on the map (own vehicle, route end points, zone draft) are orange `#E8833A`. The map layers in TypeScript (`pebbleSvg.ts`, `VehicleDots.tsx`, `RouteLayer.tsx`, the zone maps) repeat these hex values, so change them together with the CSS. `src/palette.test.ts` pins the tokens and fails when a text and background pair drops below the WCAG AA contrast of 4.5:1. The font is Atkinson Hyperlegible Next. Mobile first (390 px), buttons of at least 44 px, and motion respects `prefers-reduced-motion`.
