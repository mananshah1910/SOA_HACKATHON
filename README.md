# CraveDash Mobility Services — PS034
### Multi-Restaurant Food Ordering & Delivery Orchestration Engine

A production-grade Spring Boot 3.4 & Spring Cloud 2024 microservices platform implementing dynamic multi-restaurant menu management, real-time inventory availability, JWT + Role-Based Access Control (RBAC), API Gateway centralized routing, Netflix Eureka service discovery, Spring Cloud LoadBalancer round-robin load balancing, and transactional `Order -> Restaurant -> Payment` inter-service orchestration.

---

## Architecture Overview

```mermaid
flowchart LR
    Client["Web / Mobile Client"] --> GW["API Gateway (:8080)<br/>JWT Validation • CORS • lb:// Routing"]
    GW --> AUTH["Auth Service (:8081)<br/>JWT Issuance • Refresh • RBAC"]
    GW --> REST["Restaurant Service (:8082)<br/>Menus • Real-Time Stock"]
    GW --> ORD1["Order Service #1 (:8083)<br/>Workflow • Tracking"]
    GW --> ORD2["Order Service #2 (:8085)<br/>Load-Balanced Replica"]
    GW --> PAY["Payment Service (:8084)<br/>Idempotent Payments • Refunds"]

    ORD1 -- "OpenFeign (lb://RESTAURANT-SERVICE)" --> REST
    ORD2 -- "OpenFeign (lb://RESTAURANT-SERVICE)" --> REST
    REST -- "OpenFeign (lb://PAYMENT-SERVICE)" --> PAY
    ORD1 -- "Refund on Cancel" --> PAY
    ORD2 -- "Refund on Cancel" --> PAY

    AUTH -. "Register" .-> EUREKA["Eureka Discovery Server (:8761)"]
    REST -. "Register" .-> EUREKA
    ORD1 -. "Register" .-> EUREKA
    ORD2 -. "Register" .-> EUREKA
    PAY -. "Register" .-> EUREKA
    GW -. "Discover" .-> EUREKA
```

---

## Microservices & Ports

| Module | Service ID (Eureka) | Port(s) | Responsibilities |
| :--- | :--- | :--- | :--- |
| `cravedash-common` | *(shared library)* | — | Standardized `ApiResponse<T>`, `JwtTokenProvider`, `SecurityConstants`, shared exceptions & inter-service DTOs |
| `eureka-server` | `eureka-server` | `8761` | Netflix Eureka Service Discovery Registry |
| `api-gateway` | `api-gateway` | `8080` | Centralized entry point, reactive JWT filter, CORS, `lb://` load-balanced routing |
| `auth-service` | `AUTH-SERVICE` | `8081` | User registration, login, BCrypt hashing, JWT access/refresh token rotation, RBAC (`CUSTOMER`, `RESTAURANT_OWNER`, `DELIVERY_AGENT`, `ADMIN`) |
| `restaurant-service` | `RESTAURANT-SERVICE` | `8082` | Restaurant & menu CRUD, real-time item availability/stock updates, transactional stock reservation & downstream call to `PAYMENT-SERVICE` |
| `order-service` | `ORDER-SERVICE` | `8083`, `8085` | Multi-item order placement (`Order -> Restaurant -> Payment`), workflow state machine, delivery partner assignment, live tracking timeline, compensating cancel/refund |
| `payment-service` | `PAYMENT-SERVICE` | `8084` | Idempotent digital payment settlement (`UPI`, `CREDIT_CARD`, `DEBIT_CARD`, `WALLET`, `COD`), simulated failure support, refunds |

---

## Seeded Demo Accounts

| Username | Password | Role |
| :--- | :--- | :--- |
| `admin` | `Admin@123` | `ADMIN` |
| `owner1` | `Owner@123` | `RESTAURANT_OWNER` |
| `customer1` | `Customer@123` | `CUSTOMER` |
| `driver1` | `Driver@123` | `DELIVERY_AGENT` |

---

## Key REST API Endpoints (via API Gateway `http://localhost:8080`)

### Auth Service (`/api/auth`)
- `POST /api/auth/register` — Register a new user (`201 Created`)
- `POST /api/auth/login` — Authenticate and receive JWT access & refresh tokens (`200 OK`)
- `POST /api/auth/refresh` — Rotate refresh token for new access token
- `GET /api/auth/validate` — Validate JWT Bearer token
- `GET /api/auth/me` — Authenticated user profile
- `GET /api/auth/users` — List all users (`ADMIN`)
- `PATCH /api/auth/users/{id}/status` — Activate/deactivate user (`ADMIN`)
- `DELETE /api/auth/users/{id}` — Delete user (`ADMIN`, `204 No Content`)

### Restaurant & Menu Service (`/api/restaurants`)
- `GET /api/restaurants?city=&cuisine=&openOnly=&query=` — Public search/filter restaurants
- `GET /api/restaurants/{id}` — Public restaurant details & menu
- `POST /api/restaurants` — Create restaurant (`RESTAURANT_OWNER`, `ADMIN`)
- `PUT /api/restaurants/{id}` — Update restaurant (`RESTAURANT_OWNER`, `ADMIN`)
- `PATCH /api/restaurants/{id}/status` — Open/close restaurant (`RESTAURANT_OWNER`, `ADMIN`)
- `DELETE /api/restaurants/{id}` — Delete restaurant (`RESTAURANT_OWNER`, `ADMIN`)
- `GET /api/restaurants/{id}/menu?availableOnly=&category=&vegetarian=` — Public dynamic menu
- `POST /api/restaurants/{id}/menu` — Add menu item (`RESTAURANT_OWNER`, `ADMIN`)
- `PUT /api/restaurants/{id}/menu/{itemId}` — Update menu item (`RESTAURANT_OWNER`, `ADMIN`)
- `PATCH /api/restaurants/{id}/menu/{itemId}/availability` — Real-time availability & stock update (`RESTAURANT_OWNER`, `ADMIN`)
- `DELETE /api/restaurants/{id}/menu/{itemId}` — Delete menu item (`RESTAURANT_OWNER`, `ADMIN`)
- `POST /api/restaurants/{id}/fulfill-order` — Inter-service endpoint (stock validation/reservation -> `PAYMENT-SERVICE`)

### Order & Delivery Orchestration Service (`/api/orders`)
- `POST /api/orders` — Place multi-item order (`CUSTOMER`, `ADMIN`) triggering `Order -> Restaurant -> Payment`
- `GET /api/orders?status=&restaurantId=` — List orders (scoped to own orders for `CUSTOMER`)
- `GET /api/orders/{id}` — Order details
- `GET /api/orders/{id}/track` — Live tracking timeline, ETA, delivery partner & serving instance ID
- `PATCH /api/orders/{id}/status` — Advance state (`CONFIRMED -> PREPARING -> READY_FOR_PICKUP -> OUT_FOR_DELIVERY -> DELIVERED`) (`RESTAURANT_OWNER`, `DELIVERY_AGENT`, `ADMIN`)
- `PATCH /api/orders/{id}/assign-delivery` — Assign delivery partner (`RESTAURANT_OWNER`, `DELIVERY_AGENT`, `ADMIN`)
- `POST /api/orders/{id}/cancel` — Cancel order with compensating stock release & payment refund (`CUSTOMER`, `ADMIN`)
- `GET /api/orders/instance-info` — Returns active instance ID & port to demonstrate Eureka load balancing

### Payment Service (`/api/payments`)
- `POST /api/payments/process` — Idempotent payment transaction processing
- `GET /api/payments/{id}` — Get payment by ID
- `GET /api/payments/order/{orderNumber}` — Get payment by order number
- `GET /api/payments/customer/{customerId}` — Customer payment history
- `POST /api/payments/{id}/refund` — Refund a successful payment
- `GET /api/payments` — List all payment transactions (`ADMIN`)

---

## Testing Pyramid (Unit + Integration + Contract Testing)

| Test Category | Coverage | Test Classes |
| :--- | :--- | :--- |
| **Unit Tests** | JWT signing/validation, Gateway filter logic, Auth service & Welcome Email SMTP/fallback, Restaurant stock rollback, Order workflow state machine, Payment idempotency & refunds | `JwtTokenProviderTest`, `JwtAuthenticationGlobalFilterTest`, `AuthServiceUnitTest`, `WelcomeEmailServiceUnitTest`, `RestaurantServiceUnitTest`, `PaymentServiceUnitTest`, `OrderStatusUnitTest` |
| **Integration Tests** | Full `@SpringBootTest` + `MockMvc` + H2 JPA persistence, Spring Security RBAC (`401`/`403`), end-to-end CRUD (`POST`/`GET`/`PUT`/`PATCH`/`DELETE`), Eureka context boot | `EurekaServerApplicationTests`, `AuthIntegrationTest`, `RestaurantIntegrationTest`, `PaymentIntegrationTest`, `OrderIntegrationTest` |
| **Contract Tests (Producer & Consumer)** | JSON API contract specs (`src/test/resources/contracts/*.json`) verified against live Producers (`AUTH-SERVICE`, `PAYMENT-SERVICE`, `RESTAURANT-SERVICE`) and HTTP Contract Stubs consumed by `API-GATEWAY`, `RESTAURANT-SERVICE`, and `ORDER-SERVICE` | `AuthProducerContractTest`, `GatewayAuthContractTest`, `PaymentProducerContractTest`, `PaymentConsumerContractTest`, `RestaurantProducerContractTest`, `RestaurantConsumerContractTest` |

---

## Build, Test & Run

### 1. Run Complete Unit + Integration + Contract Test Suite
```bash
./scripts/review3-test-report.sh
# or directly via Maven:
mvn test
```

### 2. Local Cluster Deployment (Includes 2 Load-Balanced Order Service Instances)
```bash
chmod +x scripts/*.sh
./scripts/start-local.sh
./scripts/review2-demo.sh
# When finished:
./scripts/stop-local.sh
```

### 3. Docker Compose Deployment (PostgreSQL Database-per-Service + Eureka + Gateway + 2 Order Replicas)
```bash
docker compose up --build -d
```
