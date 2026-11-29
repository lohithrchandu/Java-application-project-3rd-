# Food Delivery Application

## Overview

This Java 17 application models a food delivery service that assigns restaurant orders to delivery partners. It uses the Strategy pattern to switch delivery-fee and partner-allocation rules without changing the services that call them. A service layer coordinates order management, allocation, partner registration, reassignment, and delay handling, while `OrderService` enforces allowed status changes through a transition table. Services receive a clock through `TimeProvider`, allowing tests and the demo to use predictable simulated time.

## Folder structure

```text
src/
|-- Main.java
|-- allocation/
|   |-- BalancedScoreAllocation.java
|   |-- CapacityBasedAllocation.java
|   |-- NearestPartnerAllocation.java
|   `-- PartnerAllocationStrategy.java
|-- enums/
|   |-- OrderStatus.java
|   `-- PartnerStatus.java
|-- exceptions/
|   |-- InvalidOrderStateException.java
|   |-- NoPartnerAvailableException.java
|   `-- OrderNotFoundException.java
|-- fees/
|   |-- DeliveryFeeStrategy.java
|   |-- DistanceBasedFee.java
|   |-- FlatRateFee.java
|   |-- FreeAboveThresholdFee.java
|   `-- PeakHourFee.java
|-- models/
|   |-- Customer.java
|   |-- DeliveryPartner.java
|   |-- Location.java
|   |-- Order.java
|   |-- PartnerCategory.java
|   `-- Restaurant.java
|-- services/
|   |-- AllocationService.java
|   |-- DelayMonitorService.java
|   |-- DelayReport.java
|   |-- DeliveryFeeCalculator.java
|   |-- OrderService.java
|   |-- PartnerService.java
|   `-- ReassignmentService.java
`-- utils/
    |-- DistanceCalculator.java
    |-- FakeTimeProvider.java
    |-- SystemTimeProvider.java
    `-- TimeProvider.java

tests/
|-- AllocationServiceTest.java
|-- BalancedScoreAllocationTest.java
|-- CapacityBasedAllocationTest.java
|-- DelayMonitorServiceTest.java
|-- FakeTimeProviderTest.java
|-- FeeStrategyTest.java
|-- IntegrationSmokeTest.java
|-- MainDemoTest.java
|-- ModelValidationTest.java
|-- NearestPartnerAllocationTest.java
|-- OrderServiceTest.java
|-- OrderTest.java
|-- PartnerServiceTest.java
`-- ReassignmentServiceTest.java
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

Install a JDK that includes Java 17 or newer. The sources are compiled to Java 17 bytecode. The project uses the JUnit Platform Console Standalone JAR to compile and run its JUnit 5 tests.

If `lib\junit-console.jar` is missing, download it from the official Maven Central repository:

```powershell
New-Item -ItemType Directory -Force lib | Out-Null
if (-not (Test-Path "lib\junit-console.jar")) {
    Invoke-WebRequest `
      -Uri "https://repo.maven.apache.org/maven2/org/junit/platform/junit-platform-console-standalone/1.10.2/junit-platform-console-standalone-1.10.2.jar" `
      -OutFile "lib\junit-console.jar"
}
```

From the project root, remove any old output, compile the application and tests, and run the complete test suite:

```powershell
if (Test-Path out) { Remove-Item out -Recurse -Force }
$src = Get-ChildItem src -Filter *.java -Recurse | ForEach-Object { $_.FullName }
$tests = Get-ChildItem tests -Filter *.java -Recurse | ForEach-Object { $_.FullName }
javac --release 17 -d out -cp lib\junit-console.jar $src $tests
java -jar lib\junit-console.jar execute --class-path out --scan-class-path
```

Run the demo:

```powershell
java -cp out Main
```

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
- Menu totals use decimal arithmetic and are rounded to two decimal places; monetary values and fee calculations are represented as `double`.
- The demo and tests use a fake clock for predictable time. `SystemTimeProvider` is available for use with real system time.
- Data is held in memory; there is no persistence.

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

Set `VITE_API_URL` to the compatible Spring Boot API base URL, for example `http://localhost:8080/api`. The API must be running for registration and data-backed screens to work; the Java console app in this repository does not provide these HTTP endpoints. The frontend derives its WebSocket URL from `VITE_API_URL`. Payment credentials stay on the backend.

The development-only shared-component preview is at `/__dev/components`.

Feature pages pass API data down to shared components as props and handle user actions through callbacks. Shared toast state uses context; `useApiResource` manages API requests and `useOrderTracking` owns WebSocket subscriptions and cleanup. Status labels and INR/date formatting are centralized in `shared/lib/domain.js`.

Restaurant order queues/history, partner order-progress actions, and admin customer/order/payment lists are not exposed by the current API. The frontend marks those features unavailable rather than showing fabricated records. The cart API cannot decrement an item without removing the whole line.
