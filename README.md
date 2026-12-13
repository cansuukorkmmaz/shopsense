# ShopSense

[![CI](https://github.com/cansuukorkmmaz/shopsense/actions/workflows/ci.yml/badge.svg)](https://github.com/cansuukorkmmaz/shopsense/actions/workflows/ci.yml)
![Java](https://img.shields.io/badge/Java-21-orange)
![Spring Boot](https://img.shields.io/badge/Spring%20Boot-3.5-6DB33F)
![License](https://img.shields.io/badge/license-MIT-green)

**E-commerce backend with an integrated recommendation microservice.** ShopSense handles users,
the product catalogue, carts and orders, and serves personalised product recommendations from my
Python [hybrid-recommendation-engine](https://github.com/cansuukorkmmaz/hybrid-recommendation-engine),
which runs as a separate microservice. Every view, add-to-cart and purchase is sent to the engine as
implicit feedback. If the engine is slow or down, ShopSense keeps working and serves popular products
instead.

> Türkçe açıklama: [README.tr.md](README.tr.md)

## Highlights

| Area | What is implemented |
|---|---|
| REST API | Auth, users, catalogue search (filters, paging, sorting), cart, checkout, order lifecycle, admin endpoints; RFC 9457 problem-detail errors; OpenAPI / Swagger UI |
| Security | Spring Security, stateless JWT (HS256), BCrypt, role-based access (`CUSTOMER`, `ADMIN`) |
| Persistence | PostgreSQL, JPA/Hibernate, Flyway migrations, pessimistic locking at checkout (no overselling), optimistic locking on products, price snapshots in orders |
| Microservice integration | `RestClient` with connect/read timeouts, **Resilience4j circuit breaker + retry**, graceful fallback, async event forwarding after commit |
| Caching | Redis: per-user recommendation lists (evicted on new behaviour) and popular products; cache outages degrade to misses |
| Testing | JUnit 5, Mockito, WireMock, **Testcontainers** (real PostgreSQL + Redis), JaCoCo |
| Operations | Docker multi-stage image, **one-command Docker Compose** for all four services, Actuator health/metrics/circuit-breaker endpoints, GitHub Actions CI with an end-to-end smoke test |

## Architecture

```mermaid
flowchart LR
    Client([Web / mobile client]) -- REST + JWT --> App

    subgraph App["ShopSense (Java 21, Spring Boot)"]
        direction TB
        API[Controllers] --> SVC[Services]
        SVC --> REC[RecommendationService]
        REC --> CB{{Circuit breaker<br/>+ retry + timeouts}}
        SVC -- InteractionRecordedEvent --> SYNC[Async sync<br/>after commit]
        SYNC --> CB
    end

    SVC --> PG[(PostgreSQL<br/>users, products, orders,<br/>interactions)]
    REC --> RD[(Redis<br/>cache)]
    CB -- HTTP --> ENG["hybrid-recommendation-engine<br/>(Python, FastAPI)"]
    REC -. engine down .-> FB[Popular products<br/>from PostgreSQL]
```

### How a recommendation request flows

```mermaid
sequenceDiagram
    participant C as Client
    participant S as ShopSense
    participant R as Redis
    participant E as Recommender
    participant D as PostgreSQL
    C->>S: GET /api/recommendations?k=10
    S->>R: cached ranking for user?
    alt cache hit
        R-->>S: ranked products
    else cache miss
        S->>E: GET /api/v1/users/shop-42/recommendations
        alt engine answers
            E-->>S: ranked item IDs + scores + explanations
            S->>D: load products by SKU (drop inactive / out of stock)
            S->>R: cache ranking (TTL 2 min)
        else timeout, 5xx or circuit open
            S->>D: popular products (last 30 days)
            S-->>C: source = FALLBACK
        end
    end
    S-->>C: source = RECOMMENDER, top-k products with reasons
```

### Key design decisions

- **The SKU is the shared identifier.** A product's `sku` is its item ID inside the engine, so the
  two services never share a database. The demo catalogue uses the same item IDs as the model the
  engine image trains at build time, so recommendations work out of the box.
- **Behaviour is stored first, forwarded second.** Interactions are written to PostgreSQL in the
  business transaction and published as an event. A `@TransactionalEventListener` sends them to the
  engine *after commit* on a bounded thread pool: a rolled-back order never reaches the engine, and
  checkout latency never depends on it. The table is also the data source for retraining.
- **Fail soft, not hard.** Calls have a 1 s connect / 2 s read timeout, one retry for transient
  errors and a circuit breaker (opens at 50 % failures over 10 calls, half-opens after 30 s). A 404
  for an unknown item does not count as a failure. When anything goes wrong, the user still gets a
  full list (`source: FALLBACK`).
- **Signals are weighted** by intent: view = 1, add to cart = 3, purchase = 5.
- **No overselling.** Checkout locks the product rows (`SELECT … FOR UPDATE`, in ID order to avoid
  deadlocks), checks and reserves stock, snapshots names and prices, and empties the cart in one
  transaction. Cancelling an order releases its stock.

## Quick start (Windows, macOS, Linux)

Requirements: [Docker Desktop](https://www.docker.com/products/docker-desktop/) (and Git).

```powershell
git clone https://github.com/cansuukorkmmaz/shopsense.git
cd shopsense
docker compose up --build
```

The first build takes a few minutes (it also builds the recommender from its GitHub repository and
trains its demo model). Then open:

| URL | What |
|---|---|
| http://localhost:8080/swagger-ui.html | ShopSense API (try every endpoint in the browser) |
| http://localhost:8000 | Recommendation engine demo UI and its own API docs (`/docs`) |
| http://localhost:8080/actuator/health | Health check |

**Admin account:** `admin@shopsense.local`. If you did not set `ADMIN_PASSWORD`, a random password is
printed once in the log: `docker compose logs app | findstr /C:"admin account"` (PowerShell/CMD) or
`… | grep "admin account"`.

No configuration is needed. To change ports, passwords or secrets, copy `.env.example` to `.env`
and edit it (`.env` is git-ignored).

### Try it

In Swagger UI: `POST /api/auth/register` → copy `accessToken` → **Authorize** → view a few products
(`GET /api/products/{id}`), add one to the cart, `POST /api/orders`, then call
`GET /api/recommendations`. Or from PowerShell:

```powershell
$base = "http://localhost:8080"
$auth = Invoke-RestMethod -Method Post "$base/api/auth/register" -ContentType "application/json" `
        -Body '{"email":"demo@example.com","password":"Passw0rd!","fullName":"Demo User"}'
$h = @{ Authorization = "Bearer $($auth.accessToken)" }

Invoke-RestMethod "$base/api/products/1" -Headers $h | Out-Null                       # view
Invoke-RestMethod -Method Post "$base/api/cart/items" -Headers $h -ContentType "application/json" `
        -Body '{"productId":1,"quantity":1}' | Out-Null                               # add to cart
Invoke-RestMethod -Method Post "$base/api/orders" -Headers $h | Select-Object id, status, totalAmount
(Invoke-RestMethod "$base/api/recommendations?k=5" -Headers $h).items |
        ForEach-Object { "{0,-28} {1:N2}  {2}" -f $_.product.name, $_.score, $_.reason }
```

**See the fallback:** `docker compose stop recommender`, call `/api/recommendations` again: the
response still has items, with `"source": "FALLBACK"`. After a few failed calls
`/actuator/circuitbreakers` (admin token) shows the breaker `OPEN`.
`docker compose start recommender` and it closes again within about 30 s.

## API overview

| Method | Path | Access | Description |
|---|---|---|---|
| POST | `/api/auth/register`, `/api/auth/login` | public | Get a JWT access token |
| GET | `/api/users/me` | user | Own profile |
| GET | `/api/products?q=&category=&minPrice=&maxPrice=&page=&size=&sort=` | public | Search the catalogue |
| GET | `/api/products/{id}` | public | Product details (recorded as a view when signed in) |
| GET | `/api/products/{id}/similar?k=` | public | "Customers also liked" |
| GET | `/api/categories` | public | Categories |
| GET / POST / PUT / DELETE | `/api/cart`, `/api/cart/items[/{productId}]` | user | Cart |
| POST / GET | `/api/orders`, `/api/orders/{id}`, `/api/orders/{id}/cancel` | user | Checkout and own orders |
| GET | `/api/recommendations?k=` | user | Personalised recommendations |
| GET | `/api/recommendations/popular?k=` | public | Popular products |
| POST / PUT / DELETE | `/api/products[/{id}]`, `POST /api/categories` | admin | Catalogue management |
| GET / PATCH | `/api/admin/orders`, `/api/admin/orders/{id}/status` | admin | Order management |

Full, interactive documentation: Swagger UI (`/swagger-ui.html`), OpenAPI JSON at `/v3/api-docs`.

## Running the tests

Every push runs the full test suite in GitHub Actions. To run it locally you need JDK 21,
Maven 3.9+ and Docker:

```powershell
mvn verify
```

`verify` runs both suites and writes a merged coverage report to `target/site/jacoco/index.html`.
Docker must be running for the integration tests.

- **Unit tests** (`*Test`, Mockito/WireMock, no Docker): checkout rules, stock handling, order state
  machine, JWT handling, recommendation mapping, top-up and fallback, HTTP error mapping and timeouts.
- **Integration tests** (`*IT`, Testcontainers): the whole application against real PostgreSQL 17 and
  Redis 7, with WireMock standing in for the engine. They cover authentication and authorisation,
  the full shopping flow, interaction forwarding, caching and cache eviction, fallback, timeouts and
  the circuit breaker opening.
- **CI** runs both suites, then starts the real stack with Docker Compose and runs
  [`scripts/smoke-test.sh`](scripts/smoke-test.sh) against it.

## Local development without Docker for the app

Run PostgreSQL, Redis and the recommender in Docker and the app from your IDE:

```powershell
docker compose up -d postgres redis recommender
```

PostgreSQL and Redis are not published to the host by default; add a `ports:` entry (e.g.
`"5432:5432"`) in a `docker-compose.override.yml`, then start `ShopSenseApplication` with
`DB_PASSWORD=shopsense-local`.

## Configuration

| Variable | Default | Purpose |
|---|---|---|
| `DB_URL`, `DB_USERNAME`, `DB_PASSWORD` | local PostgreSQL | Database connection |
| `REDIS_HOST`, `REDIS_PORT` | `localhost:6379` | Redis |
| `RECOMMENDER_URL` | `http://localhost:8000` | Recommendation engine |
| `RECOMMENDER_API_KEY` | empty | Sent as `X-API-Key` if set |
| `JWT_SECRET` | random per start | Base64 HMAC key (≥ 32 bytes) |
| `JWT_EXPIRATION` | `PT1H` | Token lifetime |
| `ADMIN_EMAIL`, `ADMIN_PASSWORD` | `admin@shopsense.local`, random | First admin account |
| `SEED_CATALOG` | `true` | Load the demo catalogue into an empty database |

Circuit breaker, retry and cache settings are in
[`application.yml`](src/main/resources/application.yml).

## Project structure

```
src/main/java/io/github/cansuukorkmmaz/shopsense
├── auth/            JWT issuing/verification, security filter, register/login
├── user/            user entity and profile endpoint
├── catalog/         products, categories, search specifications
├── cart/            cart lines and rules
├── order/           checkout, order lifecycle (state machine), admin endpoints
├── interaction/     behavioural events (view / add to cart / purchase)
├── recommendation/  engine client, resilience, caching, fallback, endpoints
├── config/          security, cache, async, OpenAPI, data seeding
└── common/          error handling (problem details), paging, helpers
src/main/resources/db/migration   Flyway migrations
src/main/resources/seed           demo catalogue (500 products, same IDs as the engine's demo model)
```

## Possible next steps

- Replay stored interactions into the engine after it restarts (its live feedback is in memory) and
  schedule periodic retraining from the `interactions` table.
- Replace the in-process event with a message broker (Kafka / RabbitMQ) when more consumers appear.
- Refresh tokens, rate limiting, payment provider integration.

## About this project

ShopSense was built to show how an AI service I developed in Python can be integrated into a Java
system built to enterprise standards. **The code in this repository was written by Claude
(Anthropic's AI model) at my request**, based on the scope and requirements I defined. The
recommendation engine it integrates is my own earlier project.

## License

[MIT](LICENSE)
