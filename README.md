# POS Management System

A production-grade **Point of Sale (POS) backend** for malls, supermarkets, and
retail chains — built as a **modular monolith** with Spring Boot 4 + Spring
Modulith, MySQL 8, and first-class money handling for the Nigerian market
(naira, kobo-precision arithmetic, VAT-inclusive pricing, Paystack and Monnify
payment gateways).

[![CI](https://github.com/tunde-james/pos-management-system/actions/workflows/ci.yml/badge.svg)](https://github.com/tunde-james/pos-management-system/actions/workflows/ci.yml)

**383 automated tests** run on a **fresh MySQL 8.4 per suite** (Testcontainers)
on every pull request — no shared state, no flaky fixtures, no "works on my
machine."

---

## Why a modular monolith

This codebase is one deployable with one database, but each business capability
is a **top-level package with an enforced public `api` boundary**. A Spring
Modulith verification test fails the build on any circular dependency or any
import that reaches into another module's internals.

The payoff: microservice-grade boundaries (you can extract `payments` into a
service tomorrow without renegotiating interfaces) with monolith-grade
operational simplicity (one deploy, one database, local transactions across
modules).

## What it does

| Capability | Highlights |
|---|---|
| **Authentication** | Signup/login, JWT access tokens (HS512, 15 min) + rotating refresh tokens, Argon2id password hashing, per-account login lockout and rate limiting |
| **Stores** | Chain store CRUD, one seat-admin per store (nullable-unique constraint), operating hours, business identity (RC/TIN) for receipts, data-gated reads |
| **Product catalog** | Chain-wide product masters + per-store listings (each store owns its own prices), categories, delisting with async archival, per-product tax-exemption flag |
| **Inventory** | Per-store stock with an append-only movements ledger (RECEIVED / SALE / REFUND / STOCKTAKE / DAMAGE), low-stock thresholds + scheduled email alerts, row-locked sell paths |
| **Employees** | Store staff records with hiring dual-gated to chain or seat admin; job titles (CASHIER / MANAGER / SALES_ATTENDANT) drive every till permission |
| **Customers** | Chain-wide shopper identity keyed on normalized E.164 phone (never a login), loyalty tags, atomic enroll |
| **Order & till** | Session-scoped till (one open session per operator, enforced in the database), counter checkout with snapshot pricing (name + price frozen at sale), gateway checkout with verify/revive/tray, machine + customer receipts |
| **Payments** | Paystack (REST) and Monnify (SDK) behind a single `PaymentGateway` port — router per provider, idempotent verification, TTL expiry, bank-transfer reserved accounts with revival |
| **Refunds** | Append-only corrections: the order row is **never modified**; double-refunds are physically impossible (unique constraint), stock returns are row-locked, gateway money reverses through the *original* provider |
| **Paper receipt** | VAT extracted from VAT-inclusive prices (reverse VAT at a configured rate, half-up to whole kobo), per-line VAT notes, chain-wide till numbers, cash tendered/change, RC/TIN — all pre-formatted naira display strings |

### Design decisions that will survive review

- **Money is integer kobo, end to end.** Naira (`BigDecimal`) exists only at
  the REST boundary; the whole domain computes in `long` kobo, converted once
  with `movePointRight(2).longValueExact()`. No float money anywhere.
- **The paper is a record of the past.** Prices, tax treatment, and the
  tendered amount are frozen onto the order at sale time. Editing a product
  master next month never rewrites a receipt from today.
- **Append-only corrections.** A refund is a new record pointing at the order;
  `REFUNDED` / `FULLY_REFUNDED` are derived at read time, never written.
- **Consensus by constraints, not by code.** One-open-session-per-operator,
  one-active-employment-era, double-refund prevention, and duplicate stock
  rows are all enforced with clever unique keys (nullable expressions,
  generated columns) so two racing requests get one success and one typed
  409 — even under a lost wakeup.
- **Sequences that survive concurrency.** Order numbers and till numbers are
  minted from single-row, row-locked counter tables in `REQUIRES_NEW`
  transactions — gap-free-ish, collision-free, no ABA.
- **Provider failures stay 4xx-shaped and recoverable.** Gateway retries use
  deterministic idempotency references; 409-recovery paths fetch the provider's
  existing record instead of guessing.
- **Errors are RFC 7807 Problem Details** with a stable machine-readable
  `type` URL — clients can branch on errors without parsing prose.

## Architecture

One deployable, one MySQL schema (21 Flyway migrations), nine modules with
enforced boundaries:

```mermaid
flowchart TD
    subgraph backend["pos-backend — modular monolith"]
        auth["auth<br/>signup, login, JWT, lockout"]
        users["users<br/>read-only user views"]
        store["store<br/>locations, hours, RC/TIN"]
        product["product<br/>masters, listings, tax flag"]
        inventory["inventory<br/>stock, movements, alerts"]
        employee["employee<br/>staff per store"]
        customer["customer<br/>shopper identity"]
        order["order<br/>sessions, checkout, receipts, refunds"]
        payments["payments<br/>Paystack / Monnify gateways"]
    end

    FE["React + TypeScript SPA (in progress)"] -->|REST + JWT| auth
    FE -->|REST + JWT| order
    order -->|api| product
    order -->|api| inventory
    order -->|api| customer
    order -->|api| payments
    order -->|api| store
    payments -.->|REST / SDK| PSP["Paystack / Monnify"]
    auth -->|JPA| db[("MySQL 8.4")]
    store -->|JPA| db
    product -->|JPA| db
    inventory -->|JPA| db
    order -->|JPA| db
```

Every module exposes only its `api` package (service interfaces + DTOs);
everything else is internal. Cross-module side effects flow through Spring
Modulith events with durable outbox publication (`modulith_event_publication`
table) — e.g. product delisting asynchronously archives the catalog row
without holding the sale transaction open.

## Tech stack

| Layer | Technology |
|---|---|
| Language | Java 25 (records, pattern matching, text blocks) |
| Framework | Spring Boot 4.1.1, Spring Modulith 2.1.1 |
| Security | Spring Security, JWT (JJWT, HS512), Argon2id |
| Persistence | MySQL 8.4, Spring Data JPA, Flyway (21 migrations) |
| Payments | Paystack via REST (`RestClient`), Monnify via its SDK |
| Testing | JUnit 5, AssertJ, MockMvc, **Testcontainers** (fresh MySQL per suite) |
| CI/CD | GitHub Actions (`./mvnw clean test` on every PR), Docker Compose |
| Frontend | React + TypeScript (planned; API is frontend-ready) |

## Repository layout

```
.
├── pos-backend/            # Spring Boot modular monolith (Maven)
│   ├── src/main/java/com/devtunde/posbackend/
│   │   ├── auth/           # api/ + internal/ (enforced boundary)
│   │   ├── users/  store/  product/  inventory/  employee/
│   │   ├── customer/  order/  payments/
│   │   └── common/         # RFC 7807 handling, shared validation
│   ├── src/main/resources/
│   │   ├── application.yml
│   │   └── db/migration/   # V1 … V21 (Flyway)
│   ├── src/test/java/      # 383 tests: unit + full API integration
│   └── http/               # per-module REST Client contract probes (.http)
├── docker-compose.yml      # MySQL 8.4 + backend, env from .env
├── .env.example            # every variable documented
├── CONTEXT.md              # domain language + committed module boundaries
├── AGENTS.md               # working conventions (tutorial-driven)
└── docs/adr/               # architecture decision records
```

## Getting started

**Prerequisites:** Java 25, Docker (Compose).

```bash
git clone https://github.com/tunde-james/pos-management-system.git
cd pos-management-system

cp .env.example .env        # then fill in the values (see table below)
docker compose up -d --build

curl http://localhost:4000/api/v1/stores   # → 401 means the API is healthy
```

| Variable | Purpose |
|---|---|
| `POS_DB_*` | MySQL connection (compose wires the backend to the container; host-run Maven points at `127.0.0.1:3307`) |
| `POS_DB_ROOT_PASSWORD` | Provisioning only — used by compose to init the MySQL container |
| `AUTH_JWT_SECRET` | HMAC-SHA512 signing secret, ≥ 64 characters |
| `ERRORS_BASE_URL` | Base URL for RFC 7807 `type` fields |
| `PAYSTACK_BASE_URL` / `PAYSTACK_SECRET_KEY` | Paystack sandbox (test-mode key; gateway bean is absent when empty and checkouts fail with a clear 400) |
| `MONNIFY_API_KEY` / `MONNIFY_SECRET_KEY` / `MONNIFY_CONTRACT_CODE` | Monnify sandbox (`MK_TEST_` keys auto-route to the sandbox host) |
| `SPRING_MAIL_*` (optional) | SMTP relay for low-stock alerts — deliberately **out of container health**: a broken relay must never mark the app DOWN |

Run the test suite locally (needs Docker for Testcontainers):

```bash
cd pos-backend
./mvnw clean test           # 383 tests, ~12 min, fresh MySQL per context
```

## Testing strategy

- **Every API test is a real integration test**: full Spring context, real
  security filter chain, real MySQL (Testcontainers), real Flyway schema.
  MockMvc drives the HTTP boundary; personas are minted per test (signup →
  login), never shared fixtures.
- **Money is asserted to the kobo**, including rounding edges (VAT half-up,
  tendered/change derivation, zero-rounding lines).
- **Contract probes**: each module ships `.http` files (VS Code REST Client)
  with 10+ labeled requests mixing valid and invalid payloads — a human-
  replayable spec that complements the automated suite.
- **Provider behavior is verified against the live sandboxes** during
  development; anything load-bearing about Paystack/Monnify is probed, not
  assumed from docs.

## API at a glance

Base path: `http://localhost:4000/api/v1` — all endpoints JWT-secured except
`/auth/*`.

| Area | Endpoints (selected) |
|---|---|
| Auth | `POST /auth/signup` · `POST /auth/login` · `POST /auth/refresh` · `POST /auth/logout` |
| Users | `GET /users` · `GET /users/profile` · `GET /users/{id}` |
| Stores | `POST /stores` · `GET /stores` · `GET /stores/{publicId}` · `PUT /stores/{publicId}` · `DELETE /stores/{publicId}` |
| Products | `POST /products/store/{storeId}` · `GET /products/store/{storeId}` · `PATCH /products/{publicId}` (master) · `PATCH /products/store/{storeId}/{publicId}` (listing prices) |
| Inventory | `POST /stores/{storeId}/inventory` · `GET /stores/{storeId}/inventory` · `PUT …/inventory/products/{publicId}` (stocktake) · `GET …/inventory/products/{publicId}/movements` |
| Employees | `POST /stores/{storeId}/employees` · `GET /stores/{storeId}/employees` |
| Customers | `POST /customers` · `GET /customers/phone/{phone}` (lookup) · `GET /customers` |
| Till & orders | `POST /sessions` · `POST /api/v1/orders` (checkout) · `GET /orders/{publicId}` (machine) · `GET /orders/{publicId}/receipt` (customer/paper) · `POST /orders/{publicId}/payment/verify` · `POST /orders/{publicId}/payment/revive` · `GET /orders/pending` |
| Refunds | `POST /orders/{publicId}/refunds` (the machine order read `GET /orders/{publicId}` returns the derived refund state + refund array) |

Example — the paper receipt (note: pre-formatted naira, no kobo, no ids):

```json
{
  "receiptNo": "O-005035",
  "tillNo": "T-000005",
  "storeName": "Probe Store",
  "rcNumber": "123456",
  "tin": "12345678-00001",
  "paymentMethod": "CASH",
  "total": "₦24000.00",
  "vatTotal": "VAT included in total: ₦1674.42",
  "tendered": null,
  "change": null,
  "lines": [
    {
      "name": "Milk 1L",
      "quantity": 2,
      "amount": "₦24000.00",
      "vatIncluded": "VAT (7.5%) included: ₦1674.42"
    }
  ]
}
```

## Development workflow

- **Branching:** `main` (stable) ← `develop` (integration) ← `feature/*`
  (short-lived, one ticket each).
- **Tickets** define the contract before code: red tests first (TDD), green
  wave in chunks, live sandbox probes for provider behavior, then a PR with
  structured review rounds.
- **ADR** records for significant decisions; the domain language is pinned in
  `CONTEXT.md` so terminology never drifts between sessions.

## Roadmap

- [ ] React + TypeScript frontend (the API is frontend-ready)
- [ ] Shift report — the end-of-shift document (sales, tenders, refunds,
      shortages) for store owners
- [ ] Split tenders on one order (cash + gateway) — parked ticket 0022
- [ ] Map provider 4xx/network failures to controlled 4xx responses —
      parked ticket 0021
- [ ] Deployment (host-agnostic: cloud / on-prem / VPS)

---

Built in public, tested in the open. Questions or contributions: open an
issue.
