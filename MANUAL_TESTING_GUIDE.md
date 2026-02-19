# Aviation API Wrapper - Manual Testing Guide

A comprehensive guide to manually test all features of the Aviation API Wrapper microservice: endpoints, caching, rate limiting, circuit breaker, retry mechanism, stale cache fallback, observability, and Swagger UI.

## Prerequisites

```bash
cd /Users/pam/Documents/sporty-group/aviation-api-wrapper
./gradlew clean build
java -jar build/libs/aviation-api-wrapper-1.0.0.jar
```

App runs at `http://localhost:8080`. All tests below assume this.

---

## 1. Basic Endpoint Tests

### 1.1 Happy path - IATA code (3-char)
```bash
curl -s http://localhost:8080/api/v1/airports/ATL | python3 -m json.tool
```
**Expected**: 200 with airport JSON (icao: KATL, iata: ATL, name: HARTSFIELD - JACKSON ATLANTA INTL)

### 1.2 Happy path - ICAO code (4-char)
```bash
curl -s http://localhost:8080/api/v1/airports/KJFK | python3 -m json.tool
```
**Expected**: 200 with airport JSON (icao: KJFK, iata: JFK)

### 1.3 Lowercase normalization
```bash
curl -s http://localhost:8080/api/v1/airports/atl | python3 -m json.tool
```
**Expected**: 200 - same response as ATL (auto-uppercased)

### 1.4 Airport not found
```bash
curl -s http://localhost:8080/api/v1/airports/ZZZZ | python3 -m json.tool
```
**Expected**: 404 with error JSON: `"Airport not found for code: ZZZZ"`

### 1.5 Invalid code - too short
```bash
curl -s http://localhost:8080/api/v1/airports/AB | python3 -m json.tool
```
**Expected**: 400 - `"Airport code must be 3-4 characters (IATA or ICAO)"`

### 1.6 Invalid code - too long
```bash
curl -s http://localhost:8080/api/v1/airports/ABCDE | python3 -m json.tool
```
**Expected**: 400 - `"Airport code must be 3-4 characters (IATA or ICAO)"`

### 1.7 Invalid code - special characters
```bash
curl -s 'http://localhost:8080/api/v1/airports/A-B!' | python3 -m json.tool
```
**Expected**: 400 - `"Airport code must contain only alphanumeric characters"`

### 1.8 Correlation ID present on all responses
```bash
curl -si http://localhost:8080/api/v1/airports/ATL 2>&1 | grep -i "X-Request-Id"
```
**Expected**: `X-Request-Id: <uuid>` header present

### 1.9 Custom correlation ID forwarded
```bash
curl -si -H "X-Request-Id: my-test-id-123" http://localhost:8080/api/v1/airports/ATL 2>&1 | grep -i "X-Request-Id"
```
**Expected**: `X-Request-Id: my-test-id-123` - your ID echoed back

---

## 2. Caching Tests

### 2.1 First call = cache miss, second call = cache hit
```bash
# Call 1 - cache miss (check logs for "Cache miss")
curl -s http://localhost:8080/api/v1/airports/ORD > /dev/null

# Call 2 - cache hit (check logs for "Cache hit")
curl -s http://localhost:8080/api/v1/airports/ORD > /dev/null
```
**Verify in app logs**: First call prints `Cache miss for code: ORD, fetching from provider`, second prints `Cache hit for code: ORD`

### 2.2 Verify cache stats via Prometheus
```bash
curl -s http://localhost:8080/actuator/prometheus | grep "airport_cache"
```
**Expected**: `airport_cache_hits_total` and `airport_cache_misses_total` counters incrementing

### 2.3 Cache TTL expiry
Restart with a short TTL to observe expiry:
```bash
java -jar build/libs/aviation-api-wrapper-1.0.0.jar --aviation.cache.ttl=10s
```
Then:
```bash
curl -s http://localhost:8080/api/v1/airports/ATL > /dev/null   # miss
curl -s http://localhost:8080/api/v1/airports/ATL > /dev/null   # hit
sleep 11
curl -s http://localhost:8080/api/v1/airports/ATL > /dev/null   # miss again (expired)
```
**Verify in logs**: Third call shows "Cache miss" again

---

## 3. Rate Limiting Tests

### 3.1 Client rate limit (per-IP) - headers present
```bash
curl -si http://localhost:8080/api/v1/airports/ATL 2>&1 | grep -i "X-RateLimit"
```
**Expected**:
```
X-RateLimit-Limit: 100
X-RateLimit-Remaining: 99
```

### 3.2 Client rate limit - trigger 429
Restart with a low limit:
```bash
java -jar build/libs/aviation-api-wrapper-1.0.0.jar --aviation.rate-limit.client.requests-per-minute=5
```
Then burst requests:
```bash
for i in $(seq 1 6); do
  echo "Request $i: $(curl -s -o /dev/null -w '%{http_code}' http://localhost:8080/api/v1/airports/ATL)"
done
```
**Expected**: First 5 return `200`, 6th returns `429`

### 3.3 Client rate limit - verify 429 response body and headers
```bash
# After exhausting the limit from 3.2:
curl -si http://localhost:8080/api/v1/airports/ATL
```
**Expected**:
- Status: `429`
- Headers: `Retry-After: <seconds>`, `X-RateLimit-Limit: 5`, `X-RateLimit-Remaining: 0`
- Body: `{"status":429,"error":"Too Many Requests","message":"Client rate limit exceeded. Try again in X seconds."}`

### 3.4 Endpoint rate limit (global budget) - trigger 429
Restart with a low global budget but high per-client limit:
```bash
java -jar build/libs/aviation-api-wrapper-1.0.0.jar \
  --aviation.rate-limit.client.requests-per-minute=1000 \
  --aviation.rate-limit.endpoint.requests-per-hour=5
```
Then:
```bash
for i in $(seq 1 6); do
  echo "Request $i: $(curl -s -o /dev/null -w '%{http_code}' http://localhost:8080/api/v1/airports/ATL)"
done
```
**Expected**: First 5 return `200`, 6th returns `429` with body: `"Server rate limit exceeded..."`

### 3.5 Rate limit metrics
```bash
curl -s http://localhost:8080/actuator/prometheus | grep "airport_ratelimit"
```
**Expected**: `airport_ratelimit_rejected_total{...,type="client"}` and `{...,type="endpoint"}` counters

### 3.6 Rate limit does NOT apply to actuator/swagger
```bash
# Even after /api rate limit kicks in, these still work:
curl -s -o /dev/null -w '%{http_code}' http://localhost:8080/actuator/health
curl -s -o /dev/null -w '%{http_code}' http://localhost:8080/swagger-ui/index.html
```
**Expected**: Both return `200`

---

## 4. Circuit Breaker Tests

**Settings recap**: Opens at 50% failure rate (minimum 5 calls in a window of 10). Stays open 30s. Half-open allows 3 trial calls.

### 4.1 Check circuit breaker state - healthy
```bash
curl -s http://localhost:8080/actuator/health | python3 -m json.tool
```
**Look for the `upstreamApi` component**:
```json
"upstreamApi": {
    "status": "UP",
    "details": {
        "provider": "AviationAPI",
        "circuitBreakerState": "CLOSED",
        "failureRate": "-1.0%",
        "bufferedCalls": 0,
        "failedCalls": 0
    }
}
```
(`-1.0%` means not enough calls yet to calculate)

### 4.2 Trip the circuit breaker
Point the app to a non-existent server so all upstream calls fail:
```bash
java -jar build/libs/aviation-api-wrapper-1.0.0.jar \
  --aviation.provider.base-url=http://localhost:9999 \
  --aviation.provider.timeout.connect=1s \
  --aviation.provider.timeout.read=1s
```

> **How it works:** Each user request counts as **1 call** in the circuit breaker's sliding window (the retry mechanism is internal — the CB sees one final success/failure per request). The CB requires `minimum-number-of-calls: 5` before evaluating the failure rate. With a `failure-rate-threshold: 50` and 100% failures, the CB opens after the 5th failed request.

Make 7 requests (5 minimum + margin) to trip the circuit breaker:
```bash
for i in $(seq 1 7); do
  echo "Request $i: $(curl -s -o /dev/null -w '%{http_code}' http://localhost:8080/api/v1/airports/ATL)"
done
```
**Expected**: First ~5 return `502` (Bad Gateway — provider unavailable after retries exhaust), then remaining requests return `503` (Service Unavailable — circuit breaker is open, no upstream call attempted).

Now check the circuit breaker state:
```bash
curl -s http://localhost:8080/actuator/health | python3 -m json.tool
```
**Expected**: `"circuitBreakerState": "OPEN"` and `"status": "DOWN"` for upstreamApi

### 4.3 Requests while circuit breaker is open - instant 503
```bash
curl -s http://localhost:8080/api/v1/airports/ORD | python3 -m json.tool
```
**Expected**: `503` - `"Service temporarily unavailable. The upstream provider is experiencing issues."`
This returns immediately (no upstream call attempted - circuit is open).

### 4.4 Circuit breaker recovery - OPEN to HALF_OPEN
Wait 30 seconds for the circuit breaker to transition:
```bash
sleep 30
curl -s http://localhost:8080/actuator/health | python3 -m json.tool | grep "circuitBreakerState"
```
**Expected**: `"circuitBreakerState": "HALF_OPEN"` - the next 3 calls are trial calls to test if the upstream has recovered.

### 4.5 Circuit breaker Prometheus metrics
```bash
curl -s http://localhost:8080/actuator/prometheus | grep "resilience4j_circuitbreaker"
```
**Key metrics**:
- `resilience4j_circuitbreaker_state` - current state (0=CLOSED, 1=OPEN, 2=HALF_OPEN)
- `resilience4j_circuitbreaker_failure_rate` - current failure percentage
- `resilience4j_circuitbreaker_calls_seconds_count` - total calls by outcome

---

## 5. Retry Mechanism Tests

**Settings recap**: 3 attempts total (1 initial + 2 retries). Backoff: 500ms to 1000ms. Only retries on `ResourceAccessException` (timeouts) and `HttpServerErrorException` (5xx).

### 5.1 Observe retries on connection failure
Start with a broken upstream:
```bash
java -jar build/libs/aviation-api-wrapper-1.0.0.jar \
  --aviation.provider.base-url=http://localhost:9999 \
  --aviation.provider.timeout.connect=1s
```
Then:
```bash
time curl -s http://localhost:8080/api/v1/airports/ATL | python3 -m json.tool
```
**Expected**:
- Response is `502` (Bad Gateway)
- **Total time**: ~3-4 seconds (3 attempts x 1s connect timeout + 500ms + 1000ms backoff)
- **App logs**: You'll see 3 "Fetching airport data from AviationAPI" log lines

### 5.2 No retry on 404 (airport not found)
With normal upstream:
```bash
time curl -s http://localhost:8080/api/v1/airports/ZZZZ | python3 -m json.tool
```
**Expected**:
- Response is `404` immediately (under 1 second)
- **App logs**: Only ONE "Fetching airport data" log line (no retries)
- `AirportNotFoundException` is in `ignore-exceptions`, so no retry

### 5.3 Retry metrics
```bash
curl -s http://localhost:8080/actuator/prometheus | grep "resilience4j_retry"
```
**Key metrics**:
- `resilience4j_retry_calls_total{kind="successful_without_retry"}` - calls that succeeded first try
- `resilience4j_retry_calls_total{kind="successful_with_retry"}` - calls that succeeded after retry
- `resilience4j_retry_calls_total{kind="failed_with_retry"}` - calls that failed after all retries

---

## 6. Stale Cache Fallback Tests

This tests: upstream dies and the service serves stale cached data instead of failing.

### 6.1 Verify via unit test (recommended - most reliable)
```bash
./gradlew test --tests "*AirportServiceTest.shouldFallbackToStaleCacheOnProviderFailure"
```
**Expected**: PASSED - confirms the service checks the cache again when the provider throws.

### 6.2 Verify via unit test - no fallback when cache empty
```bash
./gradlew test --tests "*AirportServiceTest.shouldThrowProviderUnavailableWhenNoFallback"
```
**Expected**: PASSED - when cache has nothing, ProviderUnavailableException is thrown (502).

---

## 7. Observability Tests

### 7.1 Health endpoint with all components
```bash
curl -s http://localhost:8080/actuator/health | python3 -m json.tool
```
**Expected components**: `diskSpace`, `ping`, `ssl`, `upstreamApi` (custom)

### 7.2 All custom Prometheus metrics
```bash
curl -s http://localhost:8080/actuator/prometheus | grep "^airport_"
```
**Expected**:
- `airport_cache_hits_total`
- `airport_cache_misses_total`
- `airport_ratelimit_rejected_total{type="client"}`
- `airport_ratelimit_rejected_total{type="endpoint"}`
- `airport_request_duration_seconds` (p50/p95/p99)
- `airport_upstream_duration_seconds` (p50/p95/p99)

### 7.3 Resilience4j metrics
```bash
curl -s http://localhost:8080/actuator/prometheus | grep "^resilience4j_"
```

### 7.4 Structured JSON logging with correlation ID
Start with JSON logging profile:
```bash
java -jar build/libs/aviation-api-wrapper-1.0.0.jar --spring.profiles.active=json-logging
```
Make a request with a custom correlation ID:
```bash
curl -H "X-Request-Id: trace-me-123" http://localhost:8080/api/v1/airports/ATL
```
**Check app logs**: Every log line is JSON with `"correlationId":"trace-me-123"`

---

## 8. Swagger / OpenAPI Tests

### 8.1 Swagger UI
Open in browser: **http://localhost:8080/swagger-ui/index.html**

**Verify**:
- `GET /api/v1/airports/{code}` endpoint visible
- All response codes documented (200, 400, 404, 429, 502, 503)
- Schema for `AirportResponseDto` and `ErrorResponseDto` shown
- "Try it out" button works

### 8.2 OpenAPI JSON spec
```bash
curl -s http://localhost:8080/v3/api-docs | python3 -m json.tool | head -20
```
**Expected**: OpenAPI 3.0 JSON with title "Aviation API Wrapper", version "1.0.0"

---

## 9. Automated Test Suite

```bash
# All 21 tests
./gradlew clean test

# Unit tests only
./gradlew test --tests "*ServiceTest" --tests "*AdapterTest"

# Integration tests only
./gradlew test --tests "*IntegrationTest"

# Architecture enforcement
./gradlew test --tests "*HexagonalArchitectureTest"
```

---

## Quick Reference - Override Config at Runtime

| What | Flag | Example value |
|---|---|---|
| Cache TTL | `--aviation.cache.ttl=` | `10s`, `1h` |
| Client rate limit | `--aviation.rate-limit.client.requests-per-minute=` | `5` |
| Endpoint rate limit | `--aviation.rate-limit.endpoint.requests-per-hour=` | `5` |
| Upstream URL | `--aviation.provider.base-url=` | `http://localhost:9999` |
| Connect timeout | `--aviation.provider.timeout.connect=` | `1s` |
| Read timeout | `--aviation.provider.timeout.read=` | `1s` |
| JSON logging | `--spring.profiles.active=` | `json-logging` |
