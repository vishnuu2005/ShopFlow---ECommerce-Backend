# ShopFlow – E-Commerce Backend

A production-style, secure, and scalable e-commerce REST API built with **Java 21**, **Spring Boot 3.x**, **Spring Security (JWT)**, **Spring Data JPA / Hibernate**, **PostgreSQL**, **Redis**, **Flyway**, **Docker**, and **OpenAPI / Swagger**.

---

## Architecture Overview

ShopFlow follows a clean layered architecture:

```text
HTTP Request
   │
   ▼
Controller (REST Validation, OpenAPI, DTOs)
   │
   ▼
Service (Transactional Business Logic, Caching, Locking, Payment Orchestration)
   │
   ▼
Repository (Spring Data JPA, Pessimistic Locking, Specifications)
   │
   ▼
PostgreSQL (ACID Persistence & Flyway Migrations) + Redis (Catalog & Search Cache)
```

### Package Structure
- `com.shopflow.config` – Redis cache & serialization configuration, OpenAPI/Swagger setup
- `com.shopflow.controller` – REST API endpoints for auth, categories, products, inventory, cart, checkout/orders, and payments
- `com.shopflow.service` – Business logic for auth, categories, products, cart, and order lifecycle
- `com.shopflow.inventory` – Atomic stock reservation, commit, release, and restoration using pessimistic write locks (`PESSIMISTIC_WRITE`)
- `com.shopflow.payment` – Payment gateway abstraction (`PaymentGateway`), `MockPaymentGateway`, and idempotent `PaymentService`
- `com.shopflow.repository` – Spring Data JPA repositories & specifications
- `com.shopflow.entity` – Normalized JPA entities and domain enums
- `com.shopflow.dto` – Request/response DTOs with Jakarta Validation
- `com.shopflow.mapper` – Entity-to-DTO mappers
- `com.shopflow.security` – Stateless JWT filter, `JwtService`, `UserPrincipal`, `SecurityConfig`
- `com.shopflow.exception` – Custom domain exceptions and centralized `@RestControllerAdvice`

---

## Database Schema & ER Diagram

Schema migrations are managed by Flyway (`src/main/resources/db/migration/V1__init_schema.sql`).

```mermaid
erDiagram
    USERS ||--o{ USER_ROLES : has
    ROLES ||--o{ USER_ROLES : assigned_to
    USERS ||--o| CARTS : owns
    CARTS ||--o{ CART_ITEMS : contains
    PRODUCTS ||--o{ CART_ITEMS : referenced_in
    CATEGORIES ||--o{ PRODUCTS : categorizes
    PRODUCTS ||--|| INVENTORY : tracks
    USERS ||--o{ ORDERS : places
    ORDERS ||--o{ ORDER_ITEMS : contains
    PRODUCTS ||--o{ ORDER_ITEMS : snapshots
    ORDERS ||--o{ PAYMENTS : paid_via
```

---

## Key Engineering Highlights

1. **Concurrency-Safe Inventory Locking**:
   - `InventoryRepository.findByProductIdForUpdate` acquires a `PESSIMISTIC_WRITE` row lock (`SELECT ... FOR UPDATE`).
   - `OrderService.checkout` sorts cart items by `productId` before acquiring locks to prevent deadlocks under concurrent checkouts.
   - Stock transitions through `availableQuantity` → `reservedQuantity` (at checkout) → committed (on `SUCCEEDED` payment) or released back to `availableQuantity` (on `FAILED` payment, cancellation, or expiration).
2. **Idempotent Payment Processing**:
   - `PaymentService.processPayment` enforces unique `idempotencyKey` per payment request, returning the original payment result on retries without double-charging.
3. **Redis Caching**:
   - Caches product details (`products`), search results (`product_search`), and categories (`categories`) with automatic `@CacheEvict` on catalog or stock mutations.
   - Sensitive user, order, and payment data is never cached in Redis.
4. **Order Lifecycle**:
   - `PENDING` → `CONFIRMED` → `PROCESSING` → `SHIPPED` → `DELIVERED` (and `CANCELLED` with automatic stock restoration for eligible states).
   - Scheduled background task (`OrderService.expirePendingOrders`) automatically cancels expired unpaid orders and releases reserved stock.

---

## API Endpoints

| Domain | Method | Endpoint | Access | Description |
| :--- | :--- | :--- | :--- | :--- |
| **Auth** | `POST` | `/api/v1/auth/register` | Public | Register a new customer |
| **Auth** | `POST` | `/api/v1/auth/login` | Public | Authenticate and get JWT |
| **Categories** | `GET` | `/api/v1/categories` | Public | List all categories |
| **Categories** | `POST/PUT/DELETE` | `/api/v1/categories/**` | `ADMIN` | Manage categories |
| **Products** | `GET` | `/api/v1/products` | Public | Search & filter (`keyword`, `categoryId`, `minPrice`, `maxPrice`, `inStock`, `page`, `size`, `sortBy`, `sortDir`) |
| **Products** | `GET` | `/api/v1/products/{id}` | Public | Get product details |
| **Products** | `POST/PUT/DELETE` | `/api/v1/products/**` | `ADMIN` | Manage products |
| **Inventory** | `GET` | `/api/v1/inventory/{productId}` | Authenticated | View product stock |
| **Inventory** | `PUT` | `/api/v1/admin/inventory/{productId}` | `ADMIN` | Update available stock |
| **Cart** | `GET` | `/api/v1/cart` | Authenticated | View cart & totals |
| **Cart** | `POST` | `/api/v1/cart/items` | Authenticated | Add item to cart |
| **Cart** | `PUT` | `/api/v1/cart/items/{productId}` | Authenticated | Update item quantity |
| **Cart** | `DELETE` | `/api/v1/cart/items/{productId}` | Authenticated | Remove item from cart |
| **Orders** | `POST` | `/api/v1/checkout` | Authenticated | Checkout cart & reserve stock |
| **Orders** | `GET` | `/api/v1/orders` | Authenticated | List user's orders |
| **Orders** | `GET` | `/api/v1/orders/{orderId}` | Owner / `ADMIN` | Get order details |
| **Orders** | `POST` | `/api/v1/orders/{orderId}/cancel` | Owner / `ADMIN` | Cancel order & restore stock |
| **Orders** | `PATCH` | `/api/v1/admin/orders/{orderId}/status` | `ADMIN` | Update fulfillment status |
| **Payments** | `POST` | `/api/v1/payments` | Owner | Process idempotent payment |
| **Payments** | `GET` | `/api/v1/payments/order/{orderId}` | Owner / `ADMIN` | List payments for order |

Swagger UI is available at: `http://localhost:8080/swagger-ui.html`

---

## Sample API Requests & Responses

### 1. Register & Login
```bash
curl -X POST http://localhost:8080/api/v1/auth/register \
  -H "Content-Type: application/json" \
  -d '{
    "email": "alice@example.com",
    "password": "Password123!",
    "fullName": "Alice Johnson"
  }'
```
Response (`201 Created`):
```json
{
  "success": true,
  "message": "User registered successfully",
  "data": {
    "accessToken": "eyJhbGciOiJIUzI1NiJ9...",
    "tokenType": "Bearer",
    "expiresInMs": 86400000,
    "userId": 1,
    "email": "alice@example.com",
    "fullName": "Alice Johnson",
    "roles": ["ROLE_CUSTOMER"]
  }
}
```

### 2. Checkout
```bash
curl -X POST http://localhost:8080/api/v1/checkout \
  -H "Authorization: Bearer <JWT_TOKEN>" \
  -H "Content-Type: application/json" \
  -d '{
    "shippingAddress": "221B Baker Street, London NW1 6XE"
  }'
```

### 3. Idempotent Payment
```bash
curl -X POST http://localhost:8080/api/v1/payments \
  -H "Authorization: Bearer <JWT_TOKEN>" \
  -H "Content-Type: application/json" \
  -d '{
    "orderId": 1,
    "idempotencyKey": "pay-order-1-attempt-1",
    "simulatedOutcome": "SUCCEED"
  }'
```

---

## Running with Docker Compose

1. Copy the environment template and customize secrets if needed:
   ```bash
   cp .env.example .env
   ```
2. Build and start PostgreSQL, Redis, and the ShopFlow API:
   ```bash
   docker compose up --build -d
   ```
3. Verify health:
   ```bash
   curl http://localhost:8080/actuator/health
   ```
4. Open Swagger UI at `http://localhost:8080/swagger-ui.html`.

---

## Running Tests

Unit and integration tests use JUnit 5, Mockito, MockMvc, and an in-memory H2 database (PostgreSQL compatibility mode):

```bash
mvn test
```

The test suite covers:
- Unit tests for `InventoryService`, `PaymentService`, and `OrderService`
- Full-stack REST integration tests (registration, JWT auth, RBAC, catalog, cart, checkout, payment)
- Concurrent multi-threaded checkout tests verifying zero overselling
- Payment failure stock release and duplicate idempotency key tests
