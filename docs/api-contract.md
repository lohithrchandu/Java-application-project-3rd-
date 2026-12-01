# Frontend API Contract

This contract records the API surface used by the current React frontend. The
response shapes below describe the minimum fields the frontend consumes; they
are not a complete schema. Where the frontend ignores a response or has no
callsite, that is called out rather than inferred.

The API base URL is `VITE_API_URL`, defaulting to
`http://localhost:8080/api`. The API client sends JSON when a request has a
body, adds `Authorization: Bearer <token>` when a token is present, treats
HTTP `204` as an empty response, and dispatches an auth-expired event after a
`401` for a request made with a token. It displays plain-text errors or JSON
errors using `error`, `message`, and optional `details`.

The role column describes the frontend context in which the endpoint is used.
The backend must independently authenticate and authorize each request.
`id` path parameters come from response identifiers; the frontend compares
restaurant IDs to route parameters as strings.

Current backend authorization: auth endpoints are public; all other endpoints
require an appropriate role and resource ownership where applicable. New
restaurant accounts initially own no restaurant. The seeded restaurant account
owns `R-BURGER`.

## REST endpoints

| Method and path | Request body | Minimum response fields used by the frontend | Frontend role context |
|---|---|---|---|
| `POST /auth/login` | `{email, password}` | `{accessToken, role}`. Role is `CUSTOMER`, `RESTAURANT`, `DELIVERY_PARTNER`, or `ADMIN`. | Public |
| `POST /auth/register` | Customer: `{email, password, name}` | `{accessToken, role}` | Public; creates customer |
| `POST /auth/register/restaurant` | `{email, password, name, x, y}` | `{accessToken, role}` | Public; creates restaurant account |
| `POST /auth/register/partner` | `{email, password, name, x, y, category}` | `{accessToken, role}` | Public; creates delivery-partner account |
| `GET /restaurants` | — | Array of `{id, name, x, y, open}` | Customer |
| `GET /restaurants/mine` | — | Array of `{id, name, x, y, open}` | Restaurant |
| `GET /restaurants/mine/orders` | — | Array of order summaries | Restaurant; only owned restaurants |
| `GET /restaurants/{id}/menu` | — | Array of `{id, name, price, available}` | Customer and restaurant |
| `POST /restaurants` | `{name, x, y, open}` | Created restaurant DTO | Restaurant; owned by caller |
| `PUT /restaurants/{id}` | `{name, x, y, open}` | Updated restaurant DTO | Restaurant; owner only |
| `DELETE /restaurants/{id}` | — | `204`; restaurant with order history is not deletable | Restaurant; owner only |
| `POST /restaurants/{id}/menu` | `{name, price, available}` | Created menu-item DTO | Restaurant; owner only |
| `PUT /restaurants/{id}/menu/{menuId}` | `{name, price, available}` | Updated menu-item DTO | Restaurant; owner only |
| `DELETE /restaurants/{id}/menu/{menuId}` | — | `204` | Restaurant; owner only |
| `GET /cart` | — | `{items: [{menuItemId, name, unitPrice, quantity}], subtotal}` | Customer |
| `POST /cart/items` | `{menuItemId, quantity}` | Updated cart, with the same minimum shape as `GET /cart` | Customer |
| `DELETE /cart/items/{id}` | —; `{id}` is the menu item ID | Updated cart, with the same minimum shape as `GET /cart` | Customer |
| `POST /checkout` | —; checkout uses the authenticated customer's cart and saved address | `{paymentMode, amount, currency, orderNumber, providerOrderId}`. `paymentMode` is `LOCAL_SIMULATION`; `amount` is integer minor currency units including per-restaurant fees. | Customer |
| `POST /payments/simulate` | `{providerOrderId, outcome}`; `outcome` is `SUCCESS`, `FAILURE`, or `CANCELLED` | `{status, failureDescription?}`; the frontend treats `CAPTURED` as success | Customer |
| `GET /orders/{orderId}/payment` | — | Payment summary for this customer's order | Customer; order owner only |
| `GET /orders` | — | Array of `{id, number, status, total, fee, placedAt, assignedPartnerId}` | Customer |
| `POST /orders/{id}/cancel` | — | Response ignored; the frontend reloads the order list | Customer |
| `GET /customers/me/delivery-address` | — | `{label, addressLine, city, postalCode, latitude, longitude}`. The frontend treats `404` as no saved address. | Customer |
| `PUT /customers/me/delivery-address` | `{label, addressLine, city, postalCode, latitude, longitude}` | Saved address, with the same minimum fields as the GET response | Customer |
| `GET /orders/{id}/tracking` | — | `{orderNumber, partnerName, currentLocation, path, destinationLatitude, destinationLongitude}`. Location points use `latitude`, `longitude`, and `recordedAt`; some location/destination values may be absent. | Customer/order owner, assigned partner, owning restaurant, or admin |
| `POST /partners/me/orders/{id}/location` | `{latitude, longitude}` | Created `{latitude, longitude, recordedAt}` point | Assigned delivery partner |
| `GET /partners` | — | Array of `{id, name, category, rating, status}` | Admin |
| `GET /partners/me` | — | `{id, name, category, rating, status}` | Delivery partner |
| `GET /partners/me/orders` | — | Array of `{id, number, status, placedAt}` | Delivery partner |
| `PATCH /partners/me/status` | `{status}`; the UI sends `AVAILABLE` or `OFFLINE` | Updated partner fields used by the profile, including `status` | Delivery partner |
| `PATCH /partners/me/orders/{id}/status` | `{status}`; `PICKED_UP` or `DELIVERED` | Updated partner order list | Assigned delivery partner |
| `GET /admin/partners` | — | Array of `{id, name, category, rating, status}` | Admin |
| `PATCH /admin/partners/{id}/status` | `{status}`; the UI offers `AVAILABLE`, `BUSY`, and `OFFLINE` | Response ignored | Admin |
| `GET /admin/restaurants` | — | Array of `{id, name, x, y, open}` | Admin |
| `GET /admin/overview` | — | `{customers, restaurants, partners, orders}` | Admin |
| `GET /admin/customers` | — | Array of `{email, name}` | Admin |
| `GET /admin/orders` | — | Array of order summaries | Admin |
| `GET /admin/payments` | — | Array of simulated payment summaries | Admin |
| `GET /admin/settings` | — | `{allocationStrategy, feeStrategy, locationCity, allocationStrategies, feeStrategies}`; supported choices are comma-separated strings | Admin |
| `PUT /admin/allocation-strategy` | `{strategy}` | `{strategy}` | Admin |
| `PUT /admin/delivery-fee-strategy` | `{strategy}` | `{strategy}` | Admin |

### Checkout and payment decisions

- Payment is a clearly labeled local simulation only; the backend must not
  initiate a real charge or require Razorpay credentials for this flow.
- `POST /checkout` creates a **pending-payment record**, not a Java domain
  order. The record supplies the amount, currency, display order number, and
  provider-neutral `providerOrderId` used by the simulator. A cart may contain
  items from several restaurants; one successful checkout creates one domain
  order per restaurant.
- A Java domain order is created only after the simulated payment succeeds.
  The existing Java order lifecycle is not extended with a `PAYMENT_PENDING`
  status. The frontend recognizes that status, but the current Java domain
  does not define it.
- Checkout retries for an unchanged cart and delivery address reuse the
  pending provider order. Replaying a terminal outcome is idempotent; a
  conflicting outcome is rejected.
- The frontend uses `providerOrderId` consistently. Payment is local only; no
  external payment provider is contacted.

### Resolved domain mapping decisions

- `Location.x` and `Location.y` are interpreted as local-plane kilometers.
  `DistanceCalculator` uses straight-line Euclidean distance and returns the
  same coordinate units.
- Restaurant and partner `x,y` values stay in that local plane. Customer GPS
  latitude/longitude is projected to the same plane from the configurable
  Bengaluru demo origin (defaults `12.9716, 77.5946`); raw degree values are
  never passed to `DistanceCalculator`. Configure the origin with
  `LOCATION_ORIGIN_LATITUDE` and `LOCATION_ORIGIN_LONGITUDE`.
- Domain restaurant IDs are strings. Domain menu maps are keyed by item name
  and store prices as `Double` major currency units. The read-only API uses
  separate stable string IDs for seeded menu items and returns the domain
  price unchanged.
- Menu-item availability is not represented by the domain model. Seeded menu
  items are available by default; restaurant owners can change availability.
- Customer address fields are ordinary text. The user must explicitly request
  browser geolocation to set a delivery pin; numeric coordinates are not
  entered manually. The city is a label, not a geocoding service.
- API partner categories exactly match the domain enum: `BIKE`, `SCOOTER`,
  `BICYCLE`, and `PREMIUM`. `OFFLINE` uses the domain reassignment flow;
  `AVAILABLE` restores/retries held orders. `BUSY` is an administrative status
  and does not override the domain's capacity eligibility.
- Every resource endpoint checks ownership as well as role. Unauthorized
  private resources return `404` to avoid disclosing another user's records.
- Partner buttons drive the existing `ASSIGNED → PICKED_UP → DELIVERED`
  lifecycle; only the assigned partner can make those transitions.
- Restaurant/menu/order money values are major-unit decimals, matching the
  domain and frontend. Checkout `amount` is an integer in minor units.

### Live tracking

The frontend derives the WebSocket host from `VITE_API_URL`, connects using
raw STOMP WebSocket (no SockJS) at `/ws`, and uses a STOMP
`Authorization: Bearer <token>` connection header. It subscribes to
`/topic/orders/{orderId}/location`. The message body is expected to be JSON
for a location point with `latitude` and `longitude`; `recordedAt` is
displayed when present. CONNECT authentication and per-order subscription
ownership are checked by the backend.

## Open questions (resolved for the demo)

The following questions were raised before implementation. These decisions
are now reflected in the backend and frontend:

1. **Resource ownership:** Every endpoint that touches a resource checks
   ownership as well as role. Unauthorized private resources return `404`.
2. **WebSocket authorization and transport:** Raw STOMP WebSocket only;
   customers, assigned partners, owning restaurants, and admins may subscribe
   to an order's location topic. CONNECT requires Bearer JWT authentication.
3. **Coordinate origin:** Configurable Bengaluru origin, default
   `12.9716, 77.5946`. Customer GPS is captured only when requested and
   projected into the domain's local-plane kilometers.
4. **Partner status and domain rules:** `OFFLINE` invokes domain reassignment;
   `AVAILABLE` restores/retries held work; `BUSY` does not bypass capacity
   eligibility.
5. **Partner category compatibility:** API categories exactly match the
   domain enum: `BIKE`, `SCOOTER`, `BICYCLE`, `PREMIUM`.
6. **Multi-restaurant carts:** Allowed. One successful checkout creates one
   order per restaurant under the same simulated payment.
7. **Money representation:** Menu, cart, and order amounts are major-unit
   decimals. Checkout `amount` is integer minor currency units.
8. **Payment idempotency:** Reuse a pending checkout for an unchanged cart
   and address. A repeated same terminal outcome is idempotent; another
   outcome is rejected.
9. **Pickup/delivery UI:** Partner pages provide pickup and delivery actions,
   with transitions restricted to the assigned partner.

## Known frontend gaps

The menu editor does not support renaming an existing item. The cart API
removes a whole item line rather than decrementing its quantity. Payment
remains a local simulation; no real charge is made.
