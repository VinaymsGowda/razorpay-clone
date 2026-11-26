# Razorpay Clone: Microservices Architecture

The former modular monolith (see `application-architecture.md` for the original domain flows) is split into
independently deployable Spring Boot 4.2 / Spring Cloud 2026.0 services. Each domain service owns its own
PostgreSQL database, its own `outbox` table and its own `dlq_event` table.

## Services

| Module | Port | Database | Responsibility |
|---|---|---|---|
| `discovery-service` | 8761 | – | Eureka server (service registry) |
| `api-gateway` | 8080 | – (Redis) | Single entry point: routing, JWT + API-key auth, per-key rate limiting |
| `merchant-service` | 8081 | `merchant_db` | Signup/login (issues JWTs), API keys, customers, merchant bank details |
| `payment-service` | 8082 | `payment_db` | Orders, payments, state machine, UPI/net-banking processors, bank simulator |
| `vault-service` | 8083 | `vault_db` | Card tokenization, encrypted PAN storage, **card processor** |
| `webhook-service` | 8084 | `webhook_db` | Webhook configs (CRUD), Kafka consumer, signed delivery with retries |
| `settlement-service` | 8085 | `settlement_db` | Daily settlement creation and payout simulation |

Shared code lives in two library modules:

| Module | Contents |
|---|---|
| `platform/common-lib` | `ApiResponse` envelope + exception/response advice, exceptions, `BaseAuditableEntity`, `Money`, shared enums, **event contracts** (`common.events`), `MerchantContext`, gateway-header security filter, Feign header propagation |
| `platform/messaging-starter` | Outbox entity/service/poller/cleanup, `dlq_event` entity/service/poller, Kafka error handler, topic creation, `/internal/dlq` admin API |

Both are Spring Boot auto-configurations (`META-INF/spring/...AutoConfiguration.imports`); a service only adds
the dependency. Single-owner code moved into its service (e.g. `CardBrand` → vault, `RedisService` → merchant,
`WebhookEventStatus` → webhook).

## Request flow and security

```text
client ──► api-gateway :8080 ──(lb:// via Eureka)──► service
            │  strips client X-Merchant-*/X-Internal-Token headers, blocks /internal/**
            │  JwtAuth     : /v1/merchants/**, /v1/merchants/webhooks/**, /v1/settlements/**
            │  ApiKeyAuth  : /v1/order/**, /v1/payments/**, /v1/vault/**  (+ rate limit)
            │  public      : /v1/auth/**
            └─ forwards X-Internal-Token, X-Auth-Type, X-Merchant-Id, X-Key-Id, X-User-Role
```

* **JWT** is issued by merchant-service and validated in the gateway with the shared `SECRET_KEY`.
* **API keys** are verified by merchant-service (`POST /internal/api-keys/verify`, same BCrypt and grace-period
  rules as before). The gateway caches successful checks in the Redis hash `gw:apikey:<keyId>` for 60s, and
  merchant-service deletes that hash when a key is revoked or rotated.
* In each service, `GatewayHeaderAuthFilter` (common-lib) rejects any request without a valid `X-Internal-Token`,
  then fills `MerchantContext` from the headers. Calls without `X-Auth-Type` (service-to-service) get the
  `INTERNAL` authority, which `/internal/**` requires.

## Service-to-service calls (OpenFeign + Eureka)

| Caller | Callee | Endpoint | Purpose |
|---|---|---|---|
| api-gateway (WebClient) | merchant | `POST /internal/api-keys/verify` | API-key authentication |
| payment (`CardPaymentStrategy`) | vault | `POST /internal/vault/charge` | Charge a card token; the PAN never leaves the vault. Failures/timeouts → payment `FAILED` (`VAULT_UNAVAILABLE`) |
| settlement | payment | `GET /internal/payments/settlements/settleable-groups` | Merchant/currency groups with captured, unclaimed payments |
| settlement | payment | `POST /internal/payments/settlements/claim` | Stamp payments with the settlement id (idempotent) |
| settlement | payment | `POST /internal/payments/settlements/{id}/settle` | CAPTURED → SETTLED after payout (idempotent, all-or-nothing) |
| settlement | payment | `POST /internal/payments/settlements/{id}/release` | Un-claim when settlement creation rolls back |
| settlement | merchant | `GET /internal/merchants/{id}/settlement-account` | Bank account at payout time |

The `Payment.settlementId` column replaces the monolith's cross-table `not exists (SettlementPayment)` check.

## Events: outbox → Kafka → DLQ

| Topic | Producer | Consumers |
|---|---|---|
| `merchants.events` | merchant (`MERCHANT_CREATED`) | – |
| `orders.events`, `payments.events`, `refund.events` | payment | webhook |
| `settlement.events` | settlement | webhook |
| `<topic>.dlq` | DLQ poller of any service (parked records) | operators |
| `<service>.retry` | that service's DLQ poller | that service only |

1. Business code calls `OutboxService.record(...)` inside its transaction, which writes a row to the service's `outbox` table.
2. `OutboxPoller` publishes due rows to the topic, with per-aggregate ordering, SKIP LOCKED, and backoff. If the broker
   is down, the poller backs off without using up attempts.
3. After 5 failed publish attempts, the row is marked `FAILED` and copied to **`dlq_event` (source `OUTBOX`)**.
4. On the consumer side, a failing listener is retried 3× in memory. After that, the record is saved to **`dlq_event`
   (source `CONSUMER`)**. If saving fails, the record is re-delivered.
5. `DlqPoller` (every 30s) re-publishes `PENDING` rows:
   * OUTBOX rows go to the original topic.
   * CONSUMER rows go to the service's own retry topic, so other consumer groups don't see duplicates.
   * After `messaging.dlq.max-replays` (3), the row is published to `<original-topic>.dlq` and marked `PARKED`.
6. `GET /internal/dlq?status=PARKED` lists rows. `POST /internal/dlq/{id}/replay` requeues one.

## Running locally

```bash
docker compose up -d                       # postgres(:5433, 5 DBs), redis, kafka, control-center
./mvnw clean install -DskipTests
./mvnw -pl discovery-service spring-boot:run   # then, each in its own terminal:
./mvnw -pl merchant-service spring-boot:run
./mvnw -pl vault-service spring-boot:run
./mvnw -pl payment-service spring-boot:run
./mvnw -pl settlement-service spring-boot:run
./mvnw -pl webhook-service spring-boot:run
./mvnw -pl api-gateway spring-boot:run
# or everything in containers:
docker compose --profile services up -d --build
```

Configuration comes from the root `.env` (`SECRET_KEY`, `DEK_ENCRYPTION_KEY`, `WEBHOOK_SECRET_ENCRYPTION_KEY`,
`INTERNAL_TOKEN`). Per-service DB settings default to the compose Postgres and can be overridden with
`<SERVICE>_DB_URL` / `_USERNAME` / `_PASSWORD`. The Postman collection works unchanged against the gateway
(`http://localhost:8080`).

## Behaviour notes

* Payments in a settlement that ends `FAILED` stay linked to it and are not re-settled. This matches the monolith.
* `vault /internal/vault/charge` does not yet check that the token belongs to the calling merchant. The monolith
  didn't check this either; it's a candidate follow-up.
