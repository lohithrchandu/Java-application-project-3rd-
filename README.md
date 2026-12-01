# Mavio — Food Delivery Application

## Overview

This project is a full-stack food-delivery demo: a Java 17 domain module, a
Spring Boot REST/STOMP backend, and a React 19 + Vite frontend. The backend
uses the existing domain for order lifecycle, distance/capacity/category-aware
partner allocation, delivery-fee strategies, reassignment, and delay handling.
The local payment flow is explicitly simulated; no real charge is made.

## Folder structure

```text
pom.xml
|-- domain/
|   |-- pom.xml
|   |-- src/main/java/       Existing domain packages and console Main
|   `-- src/test/java/       Existing JUnit 5 tests
|-- backend/
|   |-- pom.xml
|   `-- src/main/java/com/gather/backend/
|       |-- api/                  Auth and restaurant endpoints, DTOs, errors
|       |-- auth/                 In-memory accounts, BCrypt, JWT
|       |-- catalog/              In-memory demo restaurant data
|       |-- BackendApplication.java
|       `-- config/CorsConfiguration.java
|-- frontend/                React 19 + Vite application
|-- docs/api-contract.md     Frontend API contract and open questions
|-- mvnw
|-- mvnw.cmd
`-- .mvn/wrapper/            Maven Wrapper configuration
```

## How the components connect

`OrderService` owns registered orders and their lifecycle, asking `AllocationService` to assign or release partners and `DeliveryFeeCalculator` to calculate fees. The allocation and fee services delegate to their currently selected strategies; the fee calculator and time-sensitive services use an injected `TimeProvider`. `PartnerService` registers partners and coordinates pending work, while `ReassignmentService` and `DelayMonitorService` use `OrderService` to handle partner outages and late orders.

```mermaid
classDiagram
    class Location {
        +double x
        +double y
    }
    class Customer {
        +String id
        +String name
        +Location location
    }
    class Restaurant {
        +String id
        +String name
        +Location location
        +boolean open
        +Map~String, Double~ menu
    }
    class Order {
        +String id
        +Customer customer
        +Restaurant restaurant
        +List~String~ items
        +double totalAmount
        +OrderStatus status
        +DeliveryPartner assignedPartner
        +DeliveryPartner deliveredBy
        +double fee
        +LocalDateTime placedAt
        +LocalDateTime expectedBy
        +LocalDateTime deliveredAt
    }
    class DeliveryPartner {
        +String id
        +String name
        +Location location
        +PartnerCategory category
        +PartnerStatus status
        +List~Order~ currentOrders
        +double rating
    }
    class PartnerCategory {
        <<enumeration>>
        BIKE
        SCOOTER
        BICYCLE
        PREMIUM
        int maxCapacity
        double maxRangeKm
        double speedKmph
    }

    class DeliveryFeeStrategy {
        <<interface>>
        +calculateFee(Order, double, LocalDateTime) double
    }
    class DistanceBasedFee
    class FlatRateFee
    class FreeAboveThresholdFee
    class PeakHourFee

    class PartnerAllocationStrategy {
        <<interface>>
        +allocate(Order, List~DeliveryPartner~) Optional~DeliveryPartner~
    }
    class NearestPartnerAllocation
    class CapacityBasedAllocation
    class BalancedScoreAllocation

    class TimeProvider {
        <<interface>>
        +now() LocalDateTime
    }
    class FakeTimeProvider
    class SystemTimeProvider
    class DistanceCalculator

    class OrderService
    class AllocationService
    class DeliveryFeeCalculator
    class ReassignmentService
    class DelayMonitorService
    class PartnerService

    Order --> Customer : customer
    Order --> Restaurant : restaurant
    Order --> DeliveryPartner : assigned and delivered by
    Customer --> Location : location
    Restaurant --> Location : location
    DeliveryPartner --> Location : location
    DeliveryPartner --> PartnerCategory : category

    DeliveryFeeStrategy <|.. DistanceBasedFee
    DeliveryFeeStrategy <|.. FlatRateFee
    DeliveryFeeStrategy <|.. FreeAboveThresholdFee
    DeliveryFeeStrategy <|.. PeakHourFee
    PartnerAllocationStrategy <|.. NearestPartnerAllocation
    PartnerAllocationStrategy <|.. CapacityBasedAllocation
    PartnerAllocationStrategy <|.. BalancedScoreAllocation
    TimeProvider <|.. FakeTimeProvider
    TimeProvider <|.. SystemTimeProvider

    OrderService ..> AllocationService : uses
    OrderService ..> DeliveryFeeCalculator : uses
    OrderService ..> TimeProvider : uses
    AllocationService ..> PartnerAllocationStrategy : uses
    AllocationService ..> DistanceCalculator : uses
    DeliveryFeeCalculator ..> DeliveryFeeStrategy : uses
    DeliveryFeeCalculator ..> TimeProvider : uses
    ReassignmentService ..> OrderService : uses
    DelayMonitorService ..> OrderService : uses
    DelayMonitorService ..> TimeProvider : uses
    PartnerService ..> AllocationService : uses
    PartnerService ..> ReassignmentService : uses
    PartnerService ..> OrderService : uses
```

## Order lifecycle

`OrderService` allows only the transitions listed below. A status with no next status is terminal.

| Status | Allowed next statuses |
| --- | --- |
| `PLACED` | `ASSIGNED`, `CANCELLED` |
| `ASSIGNED` | `PICKED_UP`, `CANCELLED`, `REASSIGNING` |
| `REASSIGNING` | `ASSIGNED`, `CANCELLED` |
| `PICKED_UP` | `DELIVERED`, `DELAYED` |
| `DELAYED` | `DELIVERED` |
| `DELIVERED` | None |
| `CANCELLED` | None |

## Build, test, and run

Prerequisites: JDK 17 or newer and Node.js LTS with npm. The Maven Wrapper
downloads Maven, so a separate Maven installation is not required. No database
server is needed for the default H2 development database.

From the repository root, run all domain/backend tests and package the app:

```powershell
.\mvnw.cmd clean verify
```

Start the backend from the repository root:

```powershell
.\mvnw.cmd -pl backend -am package
java -jar backend\target\food-delivery-backend-1.0.0-SNAPSHOT.jar
curl.exe http://localhost:8080/actuator/health
```

In a second terminal, install frontend dependencies and start Vite:

```powershell
cd frontend
npm install
npm run dev
```

Open the Vite URL (normally `http://localhost:5173`). The frontend API base
defaults to `http://localhost:8080/api`; set `VITE_API_URL` if the backend is
elsewhere. The backend allows the Vite development origin on port 5173.

The API contract, request/response shapes, and access rules are recorded in
[docs/api-contract.md](docs/api-contract.md). Auth endpoints are public;
server-side role and ownership checks protect all other routes. The restaurant
demo account owns `R-BURGER`; a newly registered restaurant starts with no
restaurant and can create one. Admin accounts are seeded and cannot be
self-registered.

The four demo accounts are:

| Role | Email |
|---|---|
| Customer | `customer@gather.test` |
| Restaurant | `restaurant@gather.test` |
| Delivery partner | `partner@gather.test` |
| Admin | `admin@gather.test` |

Their local-development shared password is `GatherDemo123!`. Set
`DEMO_ACCOUNT_PASSWORD` before the first run to change the seeded password.
Passwords are stored as BCrypt hashes. Set `JWT_SECRET` to a private value of
at least 32 bytes outside local development; `JWT_TTL_SECONDS` configures token
lifetime. The fallback JWT secret and demo password are development-only.

The default H2 database is file-backed at `./data/gather`; the folder is
created on startup and ignored by git. Registered users, restaurant/catalog
changes, carts, addresses, checkout/payment records, orders, partner states,
strategies, and tracking paths survive a backend restart. The JPA adapter
stores a serialized application snapshot in one row for this small,
single-instance demo. The domain module defines a Spring-free repository port;
for production/multiple instances, replace the snapshot store with normalized
repositories and distributed concurrency control. Override the database with
`DATABASE_URL`, `DATABASE_USERNAME`, and `DATABASE_PASSWORD`; a PostgreSQL JDBC
driver is included. Each application mutation is serialized under a
single-process service lock to prevent duplicate capacity claims.

Customer address fields are text. To save an address, the customer explicitly
requests browser geolocation to set a delivery pin and must allow the browser
permission. The Bengaluru demo origin defaults to latitude `12.9716` and
longitude `77.5946`; set `LOCATION_ORIGIN_LATITUDE` and
`LOCATION_ORIGIN_LONGITUDE` to change it. Restaurant/partner x/y values are
local-plane kilometers. Seeded menu items are available for customer ordering
by default; restaurant accounts can change item availability in the menu studio.

The backend and frontend share the same local-only simulated payment. Checkout
amount is integer minor currency units; the system creates domain orders only
after a simulated success. One multi-restaurant checkout creates one order per
restaurant. The partner dashboard supports availability, pickup, delivery,
and location sharing. The admin dashboard can inspect orders/payments and
switch allocation/fee strategies. Delay monitoring runs on the configured
interval (`DELAY_MONITOR_INTERVAL_MS`, default 60 seconds).

Log in and use the returned Bearer token with curl from PowerShell:

```powershell
$login = curl.exe --% -sS -X POST http://localhost:8080/api/auth/login -H "Content-Type: application/json" -d "{\"email\":\"customer@gather.test\",\"password\":\"GatherDemo123!\"}"
$token = ($login | ConvertFrom-Json).accessToken
curl.exe http://localhost:8080/api/restaurants `
  -H "Authorization: Bearer $token"
curl.exe http://localhost:8080/api/restaurants/R-PIZZA/menu `
  -H "Authorization: Bearer $token"
```

Try the backend health endpoint without starting the frontend:

```powershell
curl.exe http://localhost:8080/actuator/health
```

Run the existing Java console demo:

```powershell
.\mvnw.cmd -pl domain -am package
java -cp domain\target\classes Main
```

On macOS or Linux, use `./mvnw` in place of `.\mvnw.cmd`.

## Project instructions

- Every endpoint that touches a resource must check ownership, not only role.

## Demo scenarios

1. Places a menu order, shows its fee and partner, then completes delivery.
2. Compares fee strategies, the free-delivery threshold, and the 18:00 peak-hour boundary.
3. Shows nearest, capacity-based, and balanced strategies choosing different partners, then books a real order.
4. Cancels before pickup, then demonstrates that a delivered order cannot be cancelled.
5. Reassigns an order when a partner goes offline and restores an order when its partner returns.
6. Handles a late assigned order and a late picked-up order.
7. Leaves an order waiting when no partner is available, then assigns it when a partner registers.

## Component owners

- **Allocation** — allocation strategies, `AllocationService`, and `DistanceCalculator`: [Lohith r chandu]
- **Fees** — fee strategies and `DeliveryFeeCalculator`: [M Laxmi]
- **Order management** — `OrderService` and order lifecycle transitions: [Huda shareef]
- **Integration** — shared models, time providers, reassignment, delays, partner registry, and `Main`: [Lohith r chandu]

## Assumptions and known limitations

- `PartnerCategory` capacity, range, and speed values are the team's working assumptions and may need confirmation.
- Menu totals use decimal arithmetic and are rounded to two decimal places; the existing domain represents amounts and fees as `double`.
- The demo and tests use a fake clock for predictable time. `SystemTimeProvider` is available for use with real system time.
- The application-level snapshot is a compact demo persistence design, not a normalized production schema.

## Credits

Built by a team of three-> Hudaa, Laxmi Manvi, Lohith. The fee and order-management parts were adapted from the teammates' original submissions into the shared model. No external base repository was used.


### Contributor
Huda Shareef 

## Frontend

The React 19 + Vite frontend is in `frontend/`. It uses React Router for role-aware routes and lazy-loaded role dashboards. Shared UI components live in `frontend/src/shared/`, feature screens in `frontend/src/features/`, API requests in `frontend/src/shared/api.js`, and design tokens in `frontend/src/styles/tokens.css`.

### Run and test

From the `frontend/` directory:

```powershell
npm install
npm run dev
npm run build
npm run test
```

Set `VITE_API_URL` to the Spring Boot API base URL, for example
`http://localhost:8080/api`. Cart, checkout, orders, partners, restaurants,
admin, and order-tracking WebSocket endpoints are served by the Spring Boot
backend. The Java console demo remains available independently and does not
provide HTTP endpoints. Payment credentials are not used; payment is simulated.

The development-only shared-component preview is at `/__dev/components`.

Feature pages pass API data down to shared components as props and handle user actions through callbacks. Shared toast state uses context; `useApiResource` manages API requests and `useOrderTracking` owns WebSocket subscriptions and cleanup. Status labels and INR/date formatting are centralized in `shared/lib/domain.js`.

Restaurant order queues/history, partner order-progress actions, and admin customer/order/payment lists are not exposed by the current API. The frontend marks those features unavailable rather than showing fabricated records. The cart API cannot decrement an item without removing the whole line.


Contributors of this project are 
Lohith R, 
Huda Shareef I, 
Laxmi Manvi
