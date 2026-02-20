# Aviation API Wrapper

A production-ready Java microservice that wraps the [AviationAPI](https://aviationapi.com) to provide clean, reliable airport lookups by ICAO or IATA code.

Built as a take-home assignment for **Sporty Group** (Backend Engineer).

```
GET /api/v1/airports/KJFK
```
```json
{
  "icao": "KJFK",
  "iata": "JFK",
  "name": "JOHN F KENNEDY INTL",
  "city": "NEW YORK",
  "state": "NEW YORK",
  "country": "US",
  "latitude": 40.6399,
  "longitude": -73.7787,
  "elevation": 13,
  "facility": "AIRPORT"
}
```

---

## Quick Start

### Run with Gradle

```bash
./gradlew clean build
java -jar build/libs/aviation-api-wrapper-1.0.0.jar
```

### Run with Docker

```bash
docker build -t aviation-api-wrapper .
docker run -p 8080:8080 aviation-api-wrapper
```

The service starts at **http://localhost:8080**. Try it:

```bash
curl http://localhost:8080/api/v1/airports/ATL | python3 -m json.tool
```

### Run Tests

```bash
./gradlew clean test    # 32 tests
```

### Interactive API Docs

Open **http://localhost:8080/swagger-ui/index.html** for the Swagger UI with a "Try it out" button.

---

## What This Service Does

The upstream [AviationAPI](https://aviationapi.com) is a free, public API that returns raw FAA airport data. It has no SLA, no rate limit documentation, and can be slow or unresponsive.

This wrapper turns it into something production-friendly:

- **Clean response format** -- 10 curated fields instead of 30+ raw FAA fields
- **Input normalization** -- accepts both IATA (`ATL`) and ICAO (`KATL`), case-insensitive
- **Caching** -- avoids redundant upstream calls (1h for found airports, 30m for not-found codes)
- **Resilience** -- retries with exponential backoff, circuit breaker, stale cache fallback
- **Rate limiting** -- protects both the upstream API and this service from abuse
- **Observability** -- correlation IDs, Prometheus metrics, structured logging, health checks

---

## Architecture

The project follows **hexagonal architecture** (ports and adapters), enforced at compile time by ArchUnit tests.

```
┌──────────────────────────────────────────────────────────────┐
│  Inbound Adapters                                            │
│  ┌────────────────┐  ┌──────────────────┐                    │
│  │ REST Controller│  │ Swagger/OpenAPI  │                    │
│  └───────┬────────┘  └──────────────────┘                    │
│          │                                                   │
│  ┌───────▼───────────────────────────────────────────────┐   │
│  │  Domain                                               │   │
│  │  ┌──────────────────┐  ┌──────────────────────────┐   │   │
│  │  │ GetAirportUseCase│  │ AirportService           │   │   │
│  │  │ (inbound port)   │──│ (orchestration)          │   │   │
│  │  └──────────────────┘  └────┬────────────┬────────┘   │   │
│  │                             │            │            │   │
│  │  ┌──────────────────┐  ┌────▼─────┐  ┌────▼────────┐  │   │
│  │  │ Airport          │  │ Data     │  │ Cache       │  │   │
│  │  │ CacheLookupResult│  │ Provider │  │ Port        │  │   │
│  │  │ (domain models)  │  │ (port)   │  │ (port)      │  │   │
│  │  └──────────────────┘  └─────┬────┘  └────┬────────┘  │   │
│  └──────────────────────────────┼────────────┼───────────┘   │
│          │                      │            │               │
│  Outbound Adapters              │            │               │
│  ┌──────────────────────┐  ┌────▼────┐  ┌────▼────────┐      │
│  │ AviationAPI Adapter  │  │ REST    │  │ Caffeine    │      │
│  │ (upstream HTTP calls)│  │ Client  │  │ Cache       │      │ 
│  └──────────────────────┘  └─────────┘  └─────────────┘      │
│                                                              │
│  Infrastructure (cross-cutting)                              │
│  ┌────────────┐ ┌──────────┐ ┌───────────┐ ┌────────────┐    │
│  │ Rate Limit │ │ Metrics  │ │ Corr. ID  │ │ Exception  │    │
│  │ Filters    │ │ Config   │ │ Filter    │ │ Handler    │    │
│  └────────────┘ └──────────┘ └───────────┘ └────────────┘    │
└──────────────────────────────────────────────────────────────┘
```

**Why hexagonal?** The domain layer has zero framework dependencies. The `AirportDataProvider` port means swapping AviationAPI for another data source (e.g., FlightAware, a database) requires only a new adapter -- no domain changes. This is enforced by ArchUnit: the domain package cannot import adapter or infrastructure classes.

---

## Technical Decisions

### Resilience: Circuit Breaker + Retry

The upstream API is free and has no SLA. It can be slow, return errors, or go offline entirely.

| Mechanism | Configuration | Why |
|-----------|--------------|-----|
| **Retry** | 3 attempts, 500ms exponential backoff (x2) | Handles transient failures (network blips, brief 5xx) |
| **Circuit Breaker** | Opens at 50% failure rate (10-call window), 30s recovery | Prevents cascading failure when upstream is down |
| **Stale Cache Fallback** | Returns last known good data on upstream failure | Degrades gracefully instead of failing outright |

The circuit breaker wraps the retry mechanism (`@CircuitBreaker` as outer, `@Retry` as inner). When the upstream is down, the CB opens quickly and rejects subsequent calls instantly (503) instead of letting every request wait through 3 timeout cycles.

**Recovery is lazy**: after the 30-second open period, the CB transitions to half-open only when the next real request arrives -- it doesn't poll the upstream proactively. Three trial calls determine whether to close the circuit or re-open it.

### Caching: In-Memory with Caffeine

| Choice | Reasoning |
|--------|-----------|
| **In-memory (Caffeine)** over distributed (Redis) | Single-instance service; no cluster to share state with. Caffeine provides sub-microsecond lookups with zero infrastructure overhead. A distributed cache would add operational complexity (Redis deployment, connection management, serialization) with no benefit for a single-node deployment. |
| **Positive TTL: 1 hour** | Airport data changes infrequently. 1 hour balances freshness with upstream call reduction. |
| **Negative TTL: 30 minutes** | Non-existent codes are cached to prevent repeated upstream calls for invalid lookups, but with a shorter TTL since new airports could be added. |
| **Sealed `CacheLookupResult`** | Three-state return type (`Found` / `NotFound` / `Miss`) avoids ambiguity between "not in cache" and "cached as not-found". The domain defines this contract; the infrastructure maps it to `Optional<Airport>` in Caffeine. |

### Rate Limiting: Dual-Layer with Bucket4j

| Layer | Default | Purpose |
|-------|---------|---------|
| **Per-client (IP)** | 100 req/min | Prevents a single client from monopolizing the service |
| **Per-endpoint (global)** | 800 req/hr | Protects the upstream API's implicit rate budget |

Both use the **token bucket algorithm** (Bucket4j). The per-client limit includes response headers (`X-RateLimit-Limit`, `X-RateLimit-Remaining`, `Retry-After`) so clients can self-throttle. Rate limits only apply to `/api/**` endpoints -- actuator and Swagger remain accessible.

**Why two layers?** A single per-client limit doesn't protect the upstream from many clients sending moderate traffic. A single global limit doesn't prevent one client from consuming all the budget. Both are needed.

### Observability

| Feature | Implementation | Endpoint |
|---------|---------------|----------|
| **Health checks** | Custom `UpstreamApiHealthIndicator` exposes CB state, failure rate, buffered calls | `/actuator/health` |
| **Metrics** | Micrometer timers (request duration, upstream duration), cache counters (hits, misses, negative hits), rate limit rejection counters, Resilience4j metrics (CB state, retry counts) | `/actuator/prometheus` |
| **Correlation IDs** | `X-Request-Id` header propagated through all logs and responses; auto-generated if absent | Every response |
| **Structured logging** | Logstash JSON encoder (optional `--spring.profiles.active=json-logging`) with correlation ID in MDC | stdout |

### Extensibility

The codebase is designed so future changes require **adding new code, not modifying existing code**:

- **New data provider**: Implement `AirportDataProvider` interface, register as a Spring `@Component`. Zero changes to domain, controller, caching, or error handling.
- **New cache backend** (e.g., Redis): Implement `AirportCachePort`, return `CacheLookupResult`. Domain logic stays identical.
- **New endpoints**: The rate limiting, correlation ID, and error handling infrastructure applies automatically via filters and `@RestControllerAdvice`.

### Security Considerations

- **Input validation**: Airport codes are validated (3-4 alphanumeric characters) before any processing.
- **Rate limiting**: Prevents abuse and protects the upstream API.
- **No sensitive data exposure**: Error responses include correlation IDs but no stack traces or internal details.
- **Configurable timeouts**: Connect (3s) and read (5s) timeouts prevent hanging connections to the upstream.

---

## Project Structure

```
src/main/java/com/sportygroup/aviation/
├── domain/                     # Business logic (framework-independent)
│   ├── model/                  # Airport, CacheLookupResult
│   ├── port/inbound/           # GetAirportUseCase
│   ├── port/outbound/          # AirportDataProvider, AirportCachePort
│   ├── service/                # AirportService (orchestration)
│   └── exception/              # AirportNotFoundException, ProviderUnavailableException
├── adapter/
│   ├── inbound/rest/           # AirportController, DTOs, mapper
│   └── outbound/
│       ├── aviationapi/        # AviationApiAdapter, response mapper
│       └── cache/              # CaffeineCacheAdapter
└── infrastructure/
    ├── config/                 # RestClient, Cache, RateLimit, OpenAPI configs
    ├── observability/          # CorrelationIdFilter, MetricsConfig
    ├── health/                 # UpstreamApiHealthIndicator
    ├── exception/              # GlobalExceptionHandler
    └── ratelimit/              # ClientRateLimitFilter, EndpointRateLimiter
```

---

## Test Suite

**32 tests** across 6 test classes:

| Test Class | Count | Type | What It Verifies |
|-----------|-------|------|-----------------|
| `AirportServiceTest` | 10 | Unit | Cache hit/miss, negative cache, stale fallback, CB propagation, input normalization |
| `AirportControllerIntegrationTest` | 8 | Integration | Full HTTP flow with WireMock upstream, including negative cache E2E |
| `CaffeineCacheAdapterTest` | 6 | Unit | Cache adapter mapping (Found/NotFound/Miss), eviction, metric counters |
| `AviationApiAdapterTest` | 3 | Unit | Upstream response parsing, empty response handling |
| `HexagonalArchitectureTest` | 3 | Architecture | Domain isolation, adapter boundary enforcement |
| `RateLimitIntegrationTest` | 2 | Integration | Per-client and per-endpoint rate limiting |

### Manual Testing

A comprehensive **[MANUAL_TESTING_GUIDE.md](MANUAL_TESTING_GUIDE.md)** covers all features with copy-paste bash commands:

1. Endpoint validation (happy path, 404, 400, correlation IDs)
2. Caching (hit/miss, TTL expiry, negative cache, Prometheus metrics)
3. Rate limiting (per-client 429, per-endpoint 429, header verification)
4. Circuit breaker (trip, open state, half-open trial calls, recovery)
5. Retry mechanism (exponential backoff timing, no-retry on 404)
6. Stale cache fallback
7. Observability (health, metrics, structured logging)
8. Swagger UI

Every feature has been manually tested by the author using the guide.

---

## Configuration

All settings are overridable at runtime via command-line flags:

| Setting | Flag | Default |
|---------|------|---------|
| Cache TTL | `--aviation.cache.ttl` | `1h` |
| Negative cache TTL | `--aviation.cache.negative-ttl` | `30m` |
| Client rate limit | `--aviation.rate-limit.client.requests-per-minute` | `100` |
| Endpoint rate limit | `--aviation.rate-limit.endpoint.requests-per-hour` | `800` |
| Upstream URL | `--aviation.provider.base-url` | `https://api.aviationapi.com` |
| Connect timeout | `--aviation.provider.timeout.connect` | `3s` |
| Read timeout | `--aviation.provider.timeout.read` | `5s` |
| Structured logging | `--spring.profiles.active` | (default: plain text) |

---

## Tech Stack

| Component | Technology | Version |
|-----------|-----------|---------|
| Language | Java | 17 |
| Framework | Spring Boot | 3.4.2 |
| Build | Gradle (Kotlin DSL) | 8.x |
| Resilience | Resilience4j | 2.2.0 |
| Cache | Caffeine | 3.1.8 |
| Rate Limiting | Bucket4j | 8.10.1 |
| API Docs | springdoc-openapi | 2.7.0 |
| Metrics | Micrometer + Prometheus | (managed) |
| Testing | JUnit 5, WireMock 3.10, ArchUnit 1.3 | |
| Container | Docker (Eclipse Temurin 21) | |

---

## AI Disclosure

This project was built with the assistance of an **AI coding agent** (Claude). The AI was used as a collaborative tool for code generation, architecture exploration, and debugging.

However, the significant effort was spent on **planning, reviewing, and verifying** the output:

- **Architecture decisions** (hexagonal layout, port/adapter contracts, caching strategy) were deliberated and directed by the author
- **Every feature was manually tested** using the testing guide, which uncovered real bugs (e.g., missing `spring-boot-starter-aop` dependency silently disabling all Resilience4j annotations, circuit breaker annotation ordering, test isolation issues with CB state leaking between tests)
- **Configuration values** (TTLs, thresholds, retry counts) were tuned through actual observation of the running application
- **Code was reviewed** for correctness, consistency, and adherence to hexagonal architecture principles

The AI accelerated implementation, but the engineering judgment -- what to build, why, and whether it actually works -- was the author's responsibility throughout.
