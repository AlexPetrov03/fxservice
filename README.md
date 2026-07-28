# FX Service

A Spring Boot service that exposes a foreign-exchange API: it fetches live
rates from a public provider, converts amounts against per-client account
balances, and stores a history of conversions for later lookup.

- **Spring Boot 3.5.4**, **Java 17**
- Persistence via **JPA**, **H2** in-memory by default, **PostgreSQL** for the
  `postgres` profile / Docker Compose
- Schema managed by **Liquibase**
- Rate caching with **Caffeine** (TTL)
- API docs via **SpringDoc / Swagger UI**

---

## Quick start

### Option A — `mvn spring-boot:run` (H2, zero setup)

```bash
mvn spring-boot:run
```

The service boots on `http://localhost:8080` with an in-memory H2 database that
is created and seeded by Liquibase on every start. No external setup is needed
beyond outbound HTTPS to the rate provider.

### Option B — `docker compose up` (PostgreSQL)

```bash
docker compose up --build
```

This starts PostgreSQL and the service (built via the multi-stage Dockerfile,
run as a non-root user) with the `postgres` profile active. Liquibase applies
the same migrations against Postgres on startup.

### Explore the API

- Swagger UI: `http://localhost:8080/swagger-ui.html`
- OpenAPI JSON: `http://localhost:8080/v3/api-docs`
- Health: `http://localhost:8080/actuator/health`

---

## Demo clients (seeded)

Seeded by `db/changeLog/changes/002-seed-clients.yaml` so conversions work out of
the box:

| Client ID | Balances |
|---|---|
| `CLIENT-001` | 10,000 USD and 8,000 EUR |
| `CLIENT-002` | 5,000 GBP |

---

## API

### `GET /rates?from=USD&to=EUR`

Current exchange rate between two currencies.

```bash
curl "http://localhost:8080/rates?from=USD&to=EUR"
```

```json
{ "from": "USD", "to": "EUR", "rate": 0.87658, "timestamp": "2026-07-23T12:00:00Z" }
```

`timestamp` is the instant the rate was **fetched from the provider**, cached
alongside the rate — so on a cache hit it reflects the quote's true age rather
than the time of the read.

### `POST /conversions`

Converts an amount for a client. The client is identified by the **`X-Client-Id`
header** (chosen over a body field to keep the caller identity separate from the
conversion payload and consistent across endpoints). An optional
**`Idempotency-Key`** header makes retries safe.

```bash
curl -X POST "http://localhost:8080/conversions" \
  -H "X-Client-Id: CLIENT-001" \
  -H "Idempotency-Key: 7c9e6679-7425-40de-944b-e07fc1f90ae7" \
  -H "Content-Type: application/json" \
  -d '{ "sourceCurrency": "USD", "targetCurrency": "EUR", "amount": 100.00 }'
```

```json
{
  "transactionId": "…",
  "clientId": "CLIENT-001",
  "sourceAmount": 100.00,
  "sourceCurrency": "USD",
  "targetAmount": 87.66,
  "targetCurrency": "EUR",
  "rate": 0.87658000,
  "timestamp": "2026-07-23T12:00:00Z",
  "balances": [
    { "currency": "EUR", "amount": 8087.66 },
    { "currency": "USD", "amount": 9900.00 }
  ]
}
```

### `GET /conversions?transactionId=…&date=YYYY-MM-DD&clientId=…&page=…&size=…`

Paginated history. **At least one** of `transactionId`, `date`, or `clientId`
must be provided (otherwise `400 VALIDATION_ERROR`). `date` filters on the UTC
day. Results are newest-first.

```bash
curl "http://localhost:8080/conversions?clientId=CLIENT-001&page=0&size=20"
```

### `GET /clients/{clientId}/balances`

Current balances, one row per currency held.

```bash
curl "http://localhost:8080/clients/CLIENT-001/balances"
```

---

## Error model

A single `@RestControllerAdvice` returns consistent bodies — never a stack trace:

```json
{ "code": "INSUFFICIENT_FUNDS", "message": "…", "timestamp": "…", "path": "/conversions" }
```

| Code | HTTP | When |
|---|---|---|
| `VALIDATION_ERROR` | 400 | Bad input: invalid currency, non-positive amount, no filter, missing `X-Client-Id` |
| `MALFORMED_REQUEST` | 400 | Unparseable JSON body |
| `CLIENT_NOT_FOUND` | 404 | Unknown client |
| `BALANCE_NOT_FOUND` | 404 | Known client with no balance in the source currency |
| `INSUFFICIENT_FUNDS` | 422 | Source balance below the requested amount (no record persisted) |
| `IDEMPOTENCY_CONFLICT` | 409 | `Idempotency-Key` reused with a different request payload |
| `CURRENCY_NOT_SUPPORTED` | 400 | Provider has no rate for the pair |
| `PROVIDER_UNAVAILABLE` | 503 | Rate provider timed out or errored |
| `INTERNAL_ERROR` | 500 | Anything unexpected |

---

## Design notes & trade-offs

### Money

All amounts are **BigDecimal**. Balances and amounts use **scale 2**, `HALF_EVEN`
(banker's rounding); rates use **scale 8**. `double`/`float` are never used. The
target amount is `sourceAmount × rate` rounded once, at the boundary, to scale 2.
Money math lives in one place (`MoneyMath`, in the `util` package) so the
rounding policy is applied consistently and is unit-tested.

### Concurrency — pessimistic row lock

On a conversion, the source and target balance rows are loaded with
`SELECT … FOR UPDATE` (`@Lock(PESSIMISTIC_WRITE)`) inside a single transaction,
then debited/credited and the conversion persisted — all-or-nothing.

- **Why pessimistic:** conversions are short, contention is per-client, and a row
  lock is the simplest thing that provably prevents double-spend. It removes the
  retry logic optimistic locking would need on every write.
- **Deadlock safety:** the two rows are always locked in a **canonical currency
  order** (alphabetical), so two opposite conversions for the same client can't
  deadlock by grabbing locks in opposite orders.
- **Trade-offs:** a lock is held for the provider-free critical section (the rate
  is fetched *before* locking, so a slow provider never holds a DB lock).
  Under extreme per-client contention this serialises that client's writes — an
  acceptable price for correctness here. **Alternative considered:** optimistic
  `@Version` with retry — lighter under low contention but adds retry complexity;
  pessimistic is clearer for this workload.

### Idempotency

`POST /conversions` accepts an `Idempotency-Key` header (max 128 chars; longer
keys are rejected as `400 VALIDATION_ERROR`). On success the full response is
stored in `idempotency_record`, keyed uniquely by `(client_id, idempotency_key)`,
together with a **SHA-256 fingerprint of the request payload** (source, target,
amount). A replay of the same key returns the **stored original response**
without re-fetching a rate or touching balances, so retries never double-debit.
If the same key is reused with a **different payload**, the fingerprints differ
and the request is rejected with `409 IDEMPOTENCY_CONFLICT` rather than silently
returning the wrong result. The key is re-checked *inside* the locked
transaction, so two concurrent requests with the same key can't both apply. The
stored record defines the persistence window (records can be pruned by age; no
expiry job is included here).

In the narrow case where two concurrent same-key requests carry *different*
payloads, they lock different balance rows and don't serialize; the second insert
then trips the unique `(client_id, idempotency_key)` constraint. That
`DataIntegrityViolationException` is mapped to `409 IDEMPOTENCY_CONFLICT` too,
so the abuse case never leaks a `500`.

The key memoizes **successful** conversions only. Requests that fail a terminal
validation or business check (e.g. `INSUFFICIENT_FUNDS`) are **not** stored, so
reusing the key later re-evaluates the request against current balances — the
intended contract for a financial API, where a caller should be able to retry
after topping up rather than being pinned to a stale failure.

### Caching

Rates are cached in Caffeine keyed by `from->to` with a **TTL of 10 minutes**
(`fx.cache.ttl`). Eviction is **TTL-based** (Caffeine `expireAfterWrite`):
FX rates move continuously and there is no push/invalidation signal from the provider,
so a short expiry is the honest, simple choice – it bounds staleness on the read path
without trying to guess when a rate changed. The conversion path additionally forces
a refresh below a tighter bound (see **Rate freshness** below). TTL and size are configurable.

### Rate freshness (conversion path)

The cache TTL is a read-side convenience: the `GET /rates` endpoint may serve a
quote up to the full TTL old, which is fine for display. A **conversion moves money**,
so it holds itself to a stricter bound – `fx.conversion.max-rate-age` (default **60s**).
Before a conversion commits it checks the cached quote's `fetchedAt`; if the quote is older
than that bound it is **refreshed from the provider** (and the cache updated) so the
money-moving path never executes on a rate staler than the policy allows. This makes
staleness a **deliberate, configurable choice** rather than a side effect of the display
cache: keep `max-rate-age` below `cache.ttl` to get a slow-moving display cache and a tight
conversion bound at the same time. The refresh still happens *before* any balance row
is locked, so it never holds a DB lock.

### Provider integration

The provider (Frankfurter by default) is called through a `RestClient` with
explicit **connect (2s) and read (3s) timeouts**. Failures are classified by
cause rather than lumped together: a `404`/`422` that genuinely rejects the
currency pair surfaces as `CURRENCY_NOT_SUPPORTED` (400), while throttling
(`429`), policy blocks (`401`/`403`, `5xx`), timeouts, connection errors and
malformed bodies surface as `PROVIDER_UNAVAILABLE` (503) — so callers aren't
told their currency pair is invalid when the provider is simply unavailable.
Errors are never leaked as stack traces. The provider call is made *before*
any balance row is locked, so a slow provider never holds a DB lock. Swapping
providers is a matter of a new `FxRateProvider` implementation + config.

### Validation

- Currency codes validated against **ISO-4217** (`@CurrencyCode`).
- Amounts must be **positive**, ≤ 2 decimal places, and within a sane max bound.
- `X-Client-Id` must be **non-blank**; source and target currencies must differ.
- `Idempotency-Key` is bounded to 128 characters.
- History requires at least one filter.

> The H2 console is **disabled by default** (it is an unauthenticated data
> browser). Enable it for local debugging with the `dev` profile
> (`SPRING_PROFILES_ACTIVE=dev`).

---

## Configuration

| Property / env var | Default | Purpose |
|---|---|---|
| `FX_PROVIDER_BASEURL` | `https://api.frankfurter.dev/v1` | Rate provider base URL |
| `fx.provider.connect-timeout` | `2s` | Connect timeout |
| `fx.provider.read-timeout` | `3s` | Read timeout |
| `fx.cache.ttl` | `10m` | Rate cache TTL |
| `SPRING_PROFILES_ACTIVE` | *(none → H2)* | Set `postgres` for Postgres |
| `SPRING_DATASOURCE_URL` / `_USERNAME` / `_PASSWORD` | Compose values | Postgres connection |

The provider needs **no API key**. If you switch to a provider that requires
one, add it as an environment variable and reference it from `application.yml`.

---

## Testing

```bash
mvn test
```

- **Unit tests** for the money math (`MoneyMathTest`) and the conversion service
  logic (`ConversionServiceTest`) — happy-path debit/credit, insufficient funds,
  idempotency replay, unknown client, missing balance) with the repositories and
  provider mocked.
- **Integration test** (`ConversionIntegrationTest`) — end-to-end through the full Spring context (`MockMvc`) against a **real PostgreSQL** database via **Testcontainers**, with Liquibase applying the production migrations and seed data. Only the rate provider is stubbed. Covers the happy path, idempotent replay (no double-debit), a `409` key conflict, a `422` insufficient-funds, 404s, validation `400`s, and the rates endpoint — validating the schema, dialect, and `SELECT ... FOR UPDATE` locking on the production engine. **Requires Docker.**
- **Concurrency test** (`ConcurrentConversionTest`) substantiates the
  pessimistic-lock guarantee: two simultaneous 6,000 USD conversions for a client
  holding 10,000 USD resolve to exactly one success and one insufficient-funds
  rejection, with the balance debited once. It runs on a dedicated in-memory H2
  database (H2 honours `SELECT … FOR UPDATE`), so it commits real cross-thread
  transactions and executes in any environment without Docker.
- **Provider test** (`FrankfurterRateProviderTest`) drives the real provider
  adapter against a stubbed HTTP transport (`MockRestServiceServer`), asserting
  URL building, JSON parsing, and the status-to-exception mapping (404/422 →
  `CURRENCY_NOT_SUPPORTED`, 5xx/malformed → `PROVIDER_UNAVAILABLE`) — without
  touching the network.
- **Cache test** (`RateServiceCacheTest`) proves repeated lookups for the same
  pair hit the cache once while distinct pairs are fetched independently.
- **Query test** (`ConversionQueryServiceTest`) covers the history filter
  specifications, including the UTC calendar-day boundary.
- **Validation test** (`CurrencyCodeValidatorTest`) covers the ISO-4217 check.

The service itself also runs against **real PostgreSQL** via `docker compose`
(the `postgres` profile), so the same schema and logic are exercised on Postgres
end-to-end.

---

## What I'd do next

- **Provider resilience.** Wrap the FX call in a retry-with-backoff and a circuit breaker
  (e.g. Resilience4j). Today a transient blip surfaces as a `503`; a short retry would
  absorb most, and a breaker would fail fast during a sustained outage instead
  of queuing on the read timeout.
- **A second provider** The `FxRateProvider` interface abstraction already isolates the
  vendor; I'd add a second adapter (e.g. exchangerate.host) and a config switch,
  to enable failover between providers.
- **Observability.** Expose Micrometer metrics (a Prometheus endpoint), add a request
  correlation id to logs, and record conversion counts, provider latency, and cache hit
  ratio. Right now only `health` and `info` are exposed.
- **Idempotency retention.** Add a scheduled cleanup (or DB TTL) for old `idempotency_record`
  rows so the table doesn't grow unbounded, and document the retention
  window as the formal "persistence window".