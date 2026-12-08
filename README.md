# Ticket Booking

![Java 21](https://img.shields.io/badge/Java-21-orange?logo=openjdk&logoColor=white)
![Spring Boot](https://img.shields.io/badge/Spring%20Boot-3.5-6DB33F?logo=springboot&logoColor=white)
![Kafka](https://img.shields.io/badge/Apache%20Kafka-231F20?logo=apachekafka&logoColor=white)
![Redis](https://img.shields.io/badge/Redis-DC382D?logo=redis&logoColor=white)
![PostgreSQL](https://img.shields.io/badge/PostgreSQL-16-4169E1?logo=postgresql&logoColor=white)
![k6](https://img.shields.io/badge/k6-load%20tested-7D64FF?logo=k6&logoColor=white)

A microservices platform for selling reserved seats to concerts and cinema screenings, built
around one hard requirement: **when 10 000 people click "buy" on the same block of seats in the
same second, each seat goes to exactly one of them, and no seat is ever sold twice.**

What it demonstrates:

- **Atomic seat holds** with a TTL, written by a Redis Lua script (all requested seats or none).
- **Pessimistic vs optimistic locking**, both implemented and measured under the same load.
- **Virtual waiting room** that turns an on-sale spike into a steady admission rate (backpressure).
- **CQRS**: writes go to PostgreSQL, the live seat map is read from a Redis projection.
- **Event Sourcing**: every booking is stored as its sequence of events, not as a mutable row.
- **Resilience4j** circuit breaker, bulkhead and retry around the payment provider.
- **WebSocket** seat map that updates in real time as seats are held and sold.
- **Read replica and sharding** of seat inventory by event id.
- **k6 load tests** with the results charted in this README.

> Built in stages. Each stage is a separate pull request with tests and CI; see the [roadmap](#roadmap).

## Tech stack

| Area | Technology |
|---|---|
| Languages | Java 21 (virtual threads, records), SQL, Lua (Redis scripts), JavaScript (k6 scenarios) |
| Framework | Spring Boot 3.5, Spring Cloud 2025.0 |
| Build | Gradle 9 multi-module |
| Write database | PostgreSQL 16, Spring Data JPA / Hibernate, Flyway migrations |
| Cache, holds, queue, read model | Redis 7.4 (Lettuce client), Lua scripts, sorted sets, pub/sub |
| Messaging | Apache Kafka 3.9 (KRaft), Spring for Apache Kafka |
| Event Sourcing | Own event store on PostgreSQL (append-only table, snapshots); no framework, so the mechanics stay visible |
| Real time | Spring WebSocket with STOMP |
| Resilience | Resilience4j: circuit breaker, bulkhead, retry, time limiter |
| Gateway | Spring Cloud Gateway with the Redis rate limiter |
| Waiting-room tokens | Signed JWT (HMAC) via Nimbus JOSE |
| Sharding and replica | `AbstractRoutingDataSource` routing by event id and by read-only transaction |
| API docs | springdoc-openapi (Swagger UI) |
| Testing | JUnit 5, AssertJ, Testcontainers (PostgreSQL, Redis, Kafka), Awaitility, multi-threaded concurrency tests |
| Load testing | k6, results charted with a small Python (matplotlib) script |
| Observability | Micrometer, Prometheus, Grafana |
| Infrastructure | Docker Compose, GitHub Actions CI |

## Target architecture

```mermaid
flowchart LR
    client([Buyer]) -- REST --> gw[API Gateway]
    client <-. WebSocket .-> seatmap
    gw -.admission token check.-> queue
    gw -.rate limit.-> redis[(Redis)]

    gw --> queue[queue-service<br/>waiting room]
    gw --> event[event-service<br/>catalog]
    gw --> booking[booking-service<br/>command side]
    gw --> seatmap[seatmap-service<br/>query side]

    queue -.sorted-set queue.-> redis
    booking -.atomic holds, Lua + TTL.-> redis
    booking == Resilience4j ==> payment[payment-service<br/>simulated provider]

    booking -- booking events --> kafka{{Kafka}}
    kafka --> seatmap
    seatmap -.seat-map projection.-> redis

    event --- edb[(event_db)]
    booking --- es[(event store)]
    booking --- shards[(seat inventory<br/>shard 0..N)]
    shards -.streaming.-> replica[(read replica)]
    payment --- pdb[(payment_db)]
```

| Service | Port | Responsibility | Status |
|---|---|---|---|
| `common` | – | Money type, RFC 7807 errors, lock-failure mapping, event contracts | ✅ |
| `event-service` | 8081 | Venues, halls, seat layouts, events, price categories | ✅ |
| `booking-service` | 8082 | Command side: holds, event-sourced bookings, sharded seat inventory | 🚧 |
| `queue-service` | 8083 | Virtual waiting room, admission tokens | ⏳ |
| `payment-service` | 8084 | Simulated provider with configurable latency and failure rate | ⏳ |
| `seatmap-service` | 8085 | Query side: seat-map projection in Redis, WebSocket push | ⏳ |
| `gateway` | 8080 | Single entry point, waiting-room enforcement, rate limiting | ⏳ |

## How a seat is sold

```mermaid
stateDiagram-v2
    [*] --> AVAILABLE
    AVAILABLE --> HELD: hold (all-or-nothing for the requested seats)
    HELD --> AVAILABLE: TTL expires / buyer releases / payment fails
    HELD --> SOLD: payment succeeds before the hold expires
    SOLD --> AVAILABLE: refund (admin)
```

1. The buyer joins the **waiting room** for a hot event and watches their position.
2. The queue admits buyers at a fixed rate and hands each one a short-lived **admission token**;
   the gateway rejects booking calls without a valid token.
3. The buyer opens the **seat map** (WebSocket) and sees seats turn grey as others hold them.
4. The buyer **holds** seats. All requested seats are held atomically or none are; the hold lives
   for a fixed TTL (default 10 minutes).
5. Checkout charges the card through the **payment provider**. Success marks the seats `SOLD`;
   failure or timeout releases them.
6. Holds that expire are released by a sweeper, so seats return to sale without manual action.

## Design

### 1. Atomic holds: Redis Lua + TTL

One Lua script checks every requested seat and sets all of them, or none, with an expiry:

```lua
-- KEYS = hold:{eventId}:{seatId} ...   ARGV[1] = holdId, ARGV[2] = ttl ms
for i, key in ipairs(KEYS) do
  if redis.call('EXISTS', key) == 1 then return {0, key} end   -- someone else has it
end
for i, key in ipairs(KEYS) do
  redis.call('SET', key, ARGV[1], 'PX', ARGV[2])
end
return {1}
```

Redis runs a script without interleaving other commands, so two buyers can never both pass the
check. All keys of one event share the `{eventId}` hash tag, so the script stays valid on Redis
Cluster. Redis absorbs the losing attempts before they reach a database row lock.

### 2. The database still decides: no oversell even if Redis is wrong

Redis is a fast filter, not the source of truth. A seat becomes `HELD` or `SOLD` only through a
conditional update that PostgreSQL applies atomically:

```sql
UPDATE event_seat
   SET status = 'HELD', hold_id = :holdId, held_until = :expiresAt, version = version + 1
 WHERE event_id = :eventId AND seat_id IN (:seatIds)
   AND (status = 'AVAILABLE' OR (status = 'HELD' AND held_until < now()));
-- affected rows != number of requested seats  ->  roll back, release the Redis keys
```

A `UNIQUE (event_id, seat_id)` constraint on issued tickets is the last line of defence.

### 3. Pessimistic vs optimistic locking

Both strategies sit behind one interface, chosen with `booking.lock-strategy`, so they run against
identical load:

| | Pessimistic (`SELECT … FOR UPDATE`) | Optimistic (`@Version` column) |
|---|---|---|
| Conflict handling | Second buyer waits, then sees the seat taken | Second buyer fails fast with `409 CONCURRENT_MODIFICATION` |
| Best when | Contention is high (one hot seat block) | Contention is low (large hall, spread demand) |
| Risk | Lock waits and deadlocks; seats are locked in a fixed order (by id) with `lock_timeout` set | Retry storms under heavy contention |

The [load test results](#load-test-results) show where each one wins.

### 4. Virtual waiting room

At on-sale time buyers enter a Redis sorted set (score = arrival time). The queue admits a
configured number per second and gives each admitted buyer a signed, expiring token that the
gateway checks on every booking request. Ten thousand requests in one second become a few hundred
per second at the database, and every buyer knows their position.

### 5. CQRS: write model and read model are separate

| | Command side (`booking-service`) | Query side (`seatmap-service`) |
|---|---|---|
| Store | PostgreSQL (event store + seat inventory) | Redis hash per event: `seatId -> status` |
| Optimised for | Correctness under contention | Thousands of seat-map reads per second |
| Updated by | Buyer commands | Booking events from Kafka |

The seat map never queries the booking database. It may lag the write side by milliseconds; that is
acceptable because the write side re-checks every hold.

### 6. Event Sourcing for bookings

A booking is not a row that gets overwritten. It is an append-only stream:

```
BookingStarted → SeatsHeld → PaymentRequested → PaymentSucceeded → TicketsIssued
                                              ↘ PaymentFailed → SeatsReleased
```

The current state is rebuilt by replaying the stream (with snapshots for long streams). Appends use
`UNIQUE (booking_id, sequence)`, which is optimistic concurrency at the stream level: two writers
appending the same sequence number cannot both succeed. The full history answers support questions
("why was my seat released?") and feeds the CQRS projections. Events are published to Kafka in
order from the event store itself.

### 7. Resilience around the payment provider

`payment-service` simulates a real provider: configurable latency, error rate and outages.
`booking-service` calls it through Resilience4j:

- **Circuit breaker**: when the provider keeps failing, stop calling it and fail checkout fast
  instead of holding threads and seats.
- **Bulkhead**: payment calls get a bounded pool, so a slow provider cannot starve hold requests.
- **Retry** with exponential backoff and an idempotency key per payment, so a retry never charges
  twice.
- **Time limiter**: a call that exceeds its budget is abandoned and the hold is released.

### 8. Real-time seat map over WebSocket

`seatmap-service` pushes seat status changes over STOMP/WebSocket on
`/topic/events/{eventId}/seats`. Several instances stay in sync through Redis pub/sub, so a buyer
sees the same map whichever instance they are connected to.

### 9. Read replica and sharding

- **Read replica**: read-only transactions in `booking-service` (order history, admin reports) are
  routed to a streaming replica, keeping the primary free for holds.
- **Sharding by event id**: seat inventory is split across PostgreSQL shards with
  `shard = hash(eventId) % N`. All seats of one event live on one shard, so a hold is always a
  single-shard transaction and never needs a distributed one. A hot concert takes load from one
  shard only, not the whole system.

## Load test results

Stage 8 fills this section with charts produced from k6 runs:

- **10 000 virtual users** holding seats in the same 200-seat block at the same moment:
  seats sold, oversold seats (must be **0**), p50/p95/p99 latency, throughput.
- Pessimistic vs optimistic vs Redis-first holds under that load.
- On-sale spike with and without the waiting room.
- Checkout while the payment provider is failing: circuit breaker open vs closed.

## Running locally

Requirements: Docker, JDK 21.

```bash
cp .env.example .env        # then replace the change-me values
docker compose up -d        # PostgreSQL, Kafka, Redis
./gradlew build             # compile and run all tests
```

Optional dashboards: `docker compose --profile tools up -d` starts Kafka UI on
http://localhost:8090 and RedisInsight on http://localhost:5540.

## Error format

Every service returns RFC 7807 `application/problem+json` with a stable `code` field:

```json
{
  "type": "urn:ticket-booking:error:seat-already-held",
  "title": "Seat is not available",
  "status": 409,
  "detail": "2 of the requested seats are already held",
  "code": "SEAT_ALREADY_HELD",
  "unavailableSeats": ["A-12", "A-13"]
}
```

Lost optimistic locks and lock timeouts are returned as `409 CONCURRENT_MODIFICATION`, not `500`:
under heavy contention they are an expected outcome that the client may retry.

## Roadmap

| Stage | Scope | Status |
|---|---|---|
| 0 | Project skeleton, `common` module, local infrastructure, CI | ✅ |
| 1 | `event-service`: venues, halls, seat layouts, events, price categories | ✅ |
| 2 | `booking-service`: seat inventory, holds with TTL, pessimistic, optimistic and atomic-update strategies, expiry sweeper, concurrency tests proving no oversell | ✅ |
| 3 | Redis Lua holds in front of the database | ⏳ |
| 4 | Event Sourcing for bookings, events to Kafka; `seatmap-service` CQRS projection and WebSocket push | ⏳ |
| 5 | `queue-service` and `gateway`: waiting room, admission tokens, rate limiting | ⏳ |
| 6 | `payment-service` and Resilience4j: circuit breaker, bulkhead, retry, time limiter | ⏳ |
| 7 | Read replica routing and sharding of seat inventory by event id | ⏳ |
| 8 | k6 load tests: 10 000 concurrent buyers, results charted in this README | ⏳ |
