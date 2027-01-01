# 📡 API Reference
### Smart Highway Usage-Based Tolling System

> **Back to:** [README.md](../README.md) | **Related:** [Features](FEATURES.md) · [Database Schema](DATABASE_SCHEMA.md) · [Testing Guide](TESTING_GUIDE.md)

---

## 📌 General Rules

| Rule | Detail |
|------|--------|
| **Content-Type** | `application/json` for all requests and responses |
| **Core Backend URL** | `http://localhost:8080` |
| **Simulator URL** | `http://localhost:8082` |
| **Timestamp Format** | ISO-8601 — e.g. `2026-04-01T10:30:00` |
| **Coordinate Precision** | GPS coordinates normalized to 6 decimal places |
| **Paging** | Supported on vehicle listings via `?page=0&size=20` |
| **Authentication** | Session cookie from `POST /api/auth/login`. Without it: `401`. Not allowed: `403`. Users can only reach their own data; admins can reach everything |
| **CSRF** | Every POST, PUT, PATCH and DELETE needs an `X-XSRF-TOKEN` header with the value of the `XSRF-TOKEN` cookie. `GET /api/auth/me` sets the cookie |

> ⚠️ **Critical path correction:** Notification endpoints use `/api/notifications/` — **NOT** `/api/user-notifications/`. Using the old path returns `404`.

---

## 📋 Complete Endpoint Index

### Main Backend (Port 8080)

| Method | Path | Role | Description |
|--------|------|------|-------------|
| POST | `/api/auth/login` | Public | Login |
| POST | `/api/auth/logout` | Public | End the session |
| GET | `/api/auth/me` | Public | Who is logged in |
| GET | `/api/auth/demo` | Public | The logins of demo mode. `204` outside it |
| POST | `/api/auth/register` | Public | Create an account |
| POST | `/api/auth/forgot-password` | Public | Email a password link |
| POST | `/api/auth/set-password` | Public | Use a password link |
| POST | `/api/users` | Admin | Add a user |
| GET | `/api/users/{id}` | Both | Get user |
| PUT | `/api/users/{id}` | Admin | Change name, email and phone number |
| GET | `/api/users/{id}/vehicles` | User | User's vehicles |
| POST | `/api/users/{id}/vehicles` | Admin | Add a vehicle without a request |
| POST | `/api/users/{id}/password-link` | User | Email a link for a new password |
| GET | `/api/vehicles` | Both | All vehicles (optional paging) |
| GET | `/api/vehicles/{id}` | Both | Get vehicle |
| POST | `/api/vehicle-requests` | User | Submit lifecycle request |
| GET | `/api/vehicle-requests/user/{id}` | User | Own requests |
| PUT | `/api/vehicle-requests/{id}/approve` | Admin | Approve request |
| PUT | `/api/vehicle-requests/{id}/reject` | Admin | Reject request |
| POST | `/api/profile-requests` | User | Submit profile change |
| GET | `/api/profile-requests/user/{id}` | User | Own profile requests |
| PUT | `/api/profile-requests/{id}/approve` | Admin | Approve |
| PUT | `/api/profile-requests/{id}/reject` | Admin | Reject |
| GET | `/api/highways` | Both | All highways |
| GET | `/api/highways/{id}` | Both | Get highway |
| GET | `/api/highways/search?name=` | Both | Search by name |
| POST | `/api/highways` | Admin | Create highway |
| PUT | `/api/highways/{id}/prices` | Admin | Change the prices |
| DELETE | `/api/highways/{id}` | Admin | Delete an unused highway that does not charge |
| GET | `/api/highways/{id}/road` | Both | Shape used for detection |
| POST | `/api/highways/{id}/road` | Admin | Look up the real road again |
| GET | `/api/highway-usage` | Admin | All usage records |
| GET | `/api/highway-usage/user/{userId}/current-month` | User | Toll and distance so far this month |
| GET | `/api/highway-usage/user/{userId}/trips` | User | Trips with their place on the road and price |
| GET | `/api/highway-usage/user/{userId}/trips/months` | User | The months that have trips |
| GET | `/api/locations` | Admin | Recent 200 GPS pings |
| POST | `/api/iot/data` | IoT Only | Ingest GPS data |
| GET | `/api/wallets/user/{id}` | User | Get wallet balance |
| POST | `/api/wallets/user/{id}/recharge-request` | User | Request top-up |
| GET | `/api/wallets/user/{id}/recharge-requests` | User | Recharge history |
| GET | `/api/wallets/user/{id}/transactions` | User | Wallet history |
| GET | `/api/bills/user/{id}` | User | User's bills |
| POST | `/api/bills/{id}/pay` | User | Pay bill from wallet |
| GET | `/api/notifications/user/{id}` | User | All notifications |
| GET | `/api/notifications/user/{id}/unread-count` | User | Unread count |
| PUT | `/api/notifications/{id}/read` | User | Mark one read |
| PUT | `/api/notifications/user/{id}/read-all` | User | Mark all read |
| GET | `/api/admin/vehicles` | Admin | All vehicles with owner, place, distance, alerts and open request |
| GET | `/api/admin/vehicles/{id}` | Admin | One vehicle with its trips and kilometres by highway |
| POST | `/api/admin/vehicles/{id}/pause` | Admin | Pause a vehicle: its trips are not charged |
| POST | `/api/admin/vehicles/{id}/resume` | Admin | Use a paused vehicle again |
| GET | `/api/admin/highways` | Admin | All highways with prices, kilometres and tolls of this month, and the vehicles there now |
| POST | `/api/admin/highways/{id}/start` | Admin | Start charging on a highway |
| POST | `/api/admin/highways/{id}/stop` | Admin | Stop charging on a highway |
| GET | `/api/admin/bills` | Admin | The bills of a month with wallet balances |
| GET | `/api/admin/users/{userId}/bills` | Admin | All bills of one user |
| GET | `/api/admin/bills/unbilled` | Admin | Who would get a bill for a month, and how much |
| POST | `/api/admin/bills` | Admin | Create the bills of a month |
| POST | `/api/admin/bills/{id}/collect` | Admin | Take a bill from the wallet now |
| POST | `/api/admin/bills/{id}/void` | Admin | Cancel a duplicate bill |
| POST | `/api/admin/bills/{id}/remind` | Admin | Remind the user of an unpaid bill |
| POST | `/api/admin/seed-wallets` | Admin | Seed wallets |
| POST | `/api/admin/populate-usage` | Admin | Seed test data |
| POST | `/api/admin/wallets/recharge-requests/{id}/{action}` | Admin | Approve/decline recharge |
| POST | `/api/admin/wallets/user/{id}/topup` | Admin | Manual wallet top-up |
| GET | `/api/admin/requests` | Admin | Everything that waits for an admin |
| POST | `/api/admin/alerts/{id}/review` | Admin | Close an alert |
| POST | `/api/admin/alerts/review-all` | Admin | Close all open alerts |
| GET | `/api/admin/users` | Admin | All users with wallet, vehicles and unpaid bills |
| POST | `/api/admin/users/{userId}/block` | Admin | Block an account |
| POST | `/api/admin/users/{userId}/unblock` | Admin | Unblock it |
| POST | `/api/admin/users/{userId}/password-link` | Admin | One-time link for setting a password |

### IoT Simulator (Port 8082)

| Method | Path | Description |
|--------|------|-------------|
| POST | `/api/simulation/start-all` | Start all vehicles |
| POST | `/api/simulation/stop-all` | Stop all vehicles |
| GET | `/api/simulation/status` | Running/parked counts |
| GET | `/api/simulation/vehicles` | Full vehicle + live data list |
| POST | `/api/simulation/vehicles/{id}/{action}` | Control one vehicle |
| GET | `/api/iot/settings` | Get simulation settings |
| PUT | `/api/iot/settings` | Update simulation settings |
| POST | `/api/iot/settings/reset` | Default settings |
| GET | `/api/iot/live-locations` | All active vehicle GPS (not used by a page at the moment) |

---

## 1. Authentication

### POST `/api/auth/login`

```http
POST http://localhost:8080/api/auth/login
Content-Type: application/json

{
  "email": "john@example.com",
  "password": "their password"
}
```

Users and admins log in the same way. The account decides the role.

**Success — User (200):**
```json
{
  "role": "user",
  "userId": 1,
  "name": "John Doe",
  "email": "john@example.com",
  "phoneNumber": "9876543210"
}
```

For an admin, `role` is `"admin"`.

**Error (401):** `{ "success": false, "message": "Email or password is incorrect." }`, whichever of the two was wrong.

**Error (403):** the password is right, but an admin has blocked the account.

### POST `/api/auth/logout`
**Success (204):** Empty body.

### GET `/api/auth/me`
**Success (200):** Same shape as the login response. **204** if nobody is logged in.

### POST `/api/auth/register`
```json
Request:  { "name": "John Doe", "email": "john@example.com", "phoneNumber": "9876543210", "password": "at least 8 characters" }
```
**Success (201):** Same shape as the login response. This does not log the user in.
**Errors:** `400` — `{ "success": false, "message": "..." }`

### POST `/api/auth/forgot-password`
```json
Request:  { "email": "john@example.com" }
```
**Success (200):** The same answer whether or not the email is registered. The link is only sent when `EMAIL_ENABLED=true`; otherwise an admin creates one with `POST /api/admin/users/{userId}/password-link`, which returns `{ "success": true, "link": "..." }`.

### POST `/api/auth/set-password`
```json
Request:  { "token": "the part of the link after #", "password": "at least 8 characters" }
```
**Success (200)**, or **400** if the link expired or was used. Emailed links last 1 hour and admin links 24 hours. Setting a password ends the user's other sessions.

> **Admin account:** set by `ADMIN_EMAIL` and `ADMIN_PASSWORD`. Without a password there, the first start creates one and prints it once.

---

## 2. Users — `/api/users`

### POST `/api/users` — Add a User (admin)
The user has no password yet. Give them a password link.
```json
Request:  { "name": "John Doe", "email": "john@example.com", "phoneNumber": "9876543210" }
```
**Success (201):**
```json
{
  "userId": 1, "name": "John Doe", "email": "john@example.com",
  "phoneNumber": "9876543210", "createdAt": "2026-04-01T10:00:00", "vehicles": []
}
```
**Errors:** `400` — `{ "success": false, "message": "..." }`

---

### GET `/api/users/{userId}` — Single User
**Success (200):** Single User object.
**Errors:** `404` — empty body.

---

### PUT `/api/users/{userId}` — Change a User (admin)
```json
Request:  { "name": "Updated Name", "email": "new@example.com", "phoneNumber": "9999999999" }
```
All three are needed. The user gets a notification about what changed.

**Success (200):** Updated User object.
**Errors:** `404` if there is no such user (admins cannot be changed here), or `400` if a value is wrong or belongs to someone else. Both are `{ "success": false, "message": "..." }`.

---

### GET `/api/admin/users` — Users for the Admin Page
**Success (200):** all users by name, without admins.
```json
[{
  "userId": 2, "name": "John Doe", "email": "john@example.com", "phoneNumber": "9876543210",
  "createdAt": "2026-04-01T10:00:00", "blocked": false, "hasPassword": true, "balance": 1842.5,
  "vehicles": [{ "vehicleId": 1, "number": "TN01AB1234", "type": "CAR", "status": "ACTIVE",
                 "driving": true, "gpsProblem": false, "requested": "SELL" }],
  "unpaid": [{ "month": "2026-12", "amount": 553.5, "overdue": false }]
}]
```
`requested` is a change that waits for approval. A new vehicle that waits (`ADD`) has no `vehicleId` and `status`.

---

### POST `/api/admin/users/{userId}/block` and `/unblock`
A blocked user is logged out at once, and the login answers `403` until an admin unblocks the account. Trips are still charged and billed. Users cannot be deleted, because their trips and bills would lose their owner.

**Success (200):** `{ "success": true, "message": "..." }`. **Errors:** `404`.

---

### POST `/api/users/{userId}/password-link` — Email a Password Link
For the user themselves, from the Profile page. Unlike `/api/auth/forgot-password`, it says when no email could be sent.

**Success (200):** `{ "email": "john@example.com" }`
**Errors:** `503` — `{ "message": "..." }` if email is switched off or the mail server refused it.

---

### POST `/api/users/{userId}/vehicles` — Add a Vehicle (Admin)
Adds a vehicle without a request. The owner gets a notification. Spaces and dashes in the number are removed.
```json
Request:  { "vehicleNumber": "TN01 AB 1234", "vehicleType": "CAR" }
```
**Success (201):**
```json
{
  "vehicleId": 1, "vehicleNumber": "TN01AB1234", "vehicleType": "CAR",
  "status": "ACTIVE", "registeredAt": "2026-04-01T10:00:00", "ownerId": 1
}
```
**Errors:** `400` — wrong or already registered number, or unknown type. `404` — no such user. `409` — the same number was added at the same moment.

---

## 3. Vehicles — `/api/vehicles`

### GET `/api/vehicles` — All Vehicles
Without params → array. With `?page=0&size=20` → Spring Page object:
```json
{
  "content": [ /* Vehicle objects */ ],
  "pageable": { "pageNumber": 0, "pageSize": 20, "sort": { "sorted": false } },
  "totalElements": 100, "totalPages": 5,
  "last": false, "first": true, "size": 20, "number": 0
}
```

---

## 4. Vehicle Lifecycle Requests — `/api/vehicle-requests`

### POST `/api/vehicle-requests` — Submit Request

**ADD request:**
```json
{
  "userId": "1", "requestType": "ADD",
  "requestedVehicleNumber": "TN01AB1234",
  "requestedVehicleType": "CAR",
  "reason": "New vehicle purchase"
}
```

**SELL request:**
```json
{
  "userId": "1", "requestType": "SELL",
  "vehicleId": "5", "newOwnerEmail": "buyer@example.com",
  "reason": "Selling to colleague"
}
```

The buyer needs an account. After approval, seller and buyer both get a notification.

**SCRAP / DEACTIVATE / ACTIVATE:** Include `vehicleId`. `ACTIVATE` lets a paused (deactivated) vehicle be used again. A scrapped vehicle cannot be changed any more.
**MODIFY:** Include `vehicleId`, and `requestedVehicleNumber` or `requestedVehicleType`.

`reason` is optional. Vehicle numbers are kept in capitals without spaces and dashes, so `tn01 ab-1234` is `TN01AB1234`.

**Success (200):**
```json
{
  "id": 1, "userId": 1, "vehicleId": null,
  "requestType": "ADD", "status": "PENDING",
  "requestedVehicleNumber": "TN01AB1234",
  "requestedVehicleType": "CAR",
  "newOwnerUserId": null, "reason": "New vehicle purchase",
  "adminNotes": null,
  "createdAt": "2026-04-01T10:00:00", "reviewedAt": null
}
```
**Errors (400):** `{ "message": "That vehicle number is already registered." }`

---

### PUT `/api/vehicle-requests/{id}/approve`
```json
Request (optional): { "adminNotes": "Documents verified. Approved." }
```
**Success (200):** Updated VehicleRequest with `status: "APPROVED"` and `reviewedAt` set.
**Errors:** `400` — `{ "message": "This request was already approved." }`. Rejecting and profile requests answer the same way.

---

### PUT `/api/vehicle-requests/{id}/reject`
```json
Request (optional): { "adminNotes": "Insufficient documentation." }
```
**Success (200):** Updated VehicleRequest with `status: "REJECTED"`.

---

## 5. Profile Update Requests — `/api/profile-requests`

### POST `/api/profile-requests`
```json
{
  "userId": "1",
  "requestedName": "Albert Joseph",
  "requestedEmail": "albert.joseph@example.com",
  "requestedPhone": "9999999999"
}
```
Send only what should change. Values are checked like those of a new user.

**Success (200):**
```json
{
  "id": 1, "userId": 1,
  "currentName": "Albert J", "currentEmail": "albert@example.com", "currentPhone": "9876543210",
  "requestedName": "Albert Joseph", "requestedEmail": "albert.joseph@example.com", "requestedPhone": "9999999999",
  "status": "PENDING", "adminNotes": null,
  "createdAt": "2026-04-01T10:00:00", "reviewedAt": null
}
```
**Errors (400):** `{ "message": "That email is already registered to someone else." }`

---

### PUT `/api/profile-requests/{id}/approve`
```json
Request (optional): { "adminNotes": "Identity verified." }
```
**Success (200):** Updated ProfileUpdateRequest with `status: "APPROVED"`. Only the requested changes are made; the other details stay as they are now.

---

## 6. Highways — `/api/highways`

### POST `/api/highways`
```json
{
  "highwayName": "NH-44 Bangalore-Salem",
  "startLatitude": 12.9716, "startLongitude": 77.5946,
  "endLatitude": 11.6643, "endLongitude": 78.1460,
  "ratePerKmForCar": 2.5,
  "ratePerKmForBike": 1.5,
  "ratePerKmForTruck": 4.0,
  "ratePerKmForBus": 3.5
}
```
All four prices are needed: 0.01 to 1000, with up to 2 decimals. The name must be new and the two points at least 1 km apart, otherwise `400` with a `message`.

**Success (201):**
```json
{
  "highwayId": 1, "highwayName": "NH-44 Bangalore-Salem",
  "startLatitude": 12.9716, "startLongitude": 77.5946,
  "endLatitude": 11.6643, "endLongitude": 78.1460,
  "ratePerKmForCar": 2.5, "ratePerKmForBike": 1.5, "ratePerKmForTruck": 4.0, "ratePerKmForBus": 3.5,
  "chargingStoppedAt": "2027-01-01T21:00:00",
  "roadUpdatedAt": "2026-12-30T21:00:00", "roadLengthKm": 203.4
}
```
`chargingStoppedAt` is `null` while a highway charges. A new one does not charge until `POST /api/admin/highways/{id}/start`.

Adding a highway also looks up its real road. If none is found, `roadUpdatedAt` and `roadLengthKm` are `null` and a straight line is used until `POST /api/highways/{id}/road` succeeds (`502` if it does not).

### PUT `/api/highways/{id}/prices`
The four `ratePerKmFor…` fields as above. Trips that have begun keep their price.

### DELETE `/api/highways/{id}`
**Success:** `204`. `400` with a `message` if it has trips or still charges.

### POST `/api/admin/highways/{id}/stop` and `/start`
Stopping ends the trips in progress there; what was driven so far is charged. Until charging is started again, pings on this road count as not on a highway.

### GET `/api/admin/highways`
```json
[{
  "highwayId": 1, "highwayName": "Chennai-Bangalore Highway", "lengthKm": 327.1, "roadKnown": true, "charging": true,
  "ratePerKmForCar": 2.3, "ratePerKmForBike": 1.1, "ratePerKmForTruck": 6.5, "ratePerKmForBus": 6.5,
  "kmThisMonth": 7.0, "tollsThisMonth": 34.36, "used": true,
  "vehicles": [{ "vehicleId": 1, "vehicleType": "CAR", "km": 112.7, "back": false }]
}]
```
`km` counts from the start of the road; `back` means the vehicle drives towards the start.

### GET `/api/highways/{id}/road`
`{ "lengthKm": 203.4, "lines": [ [[12.9716, 77.5946], ...], ... ] }`, usually one line per driving direction.

---

### GET `/api/highways/search?name={name}`
**Success (200):** Single Highway object.
**Errors:** `404` — empty body.

---

## 7. Highway Usage — `/api/highway-usage`

### GET `/api/highway-usage` — All Records (Admin)
**Success (200):**
```json
[{
  "id": 1, "vehicleId": 5, "highwayId": 2,
  "distanceTraveled": 12.34,
  "entryTimestamp": "2026-04-01T08:00:00",
  "exitTimestamp": "2026-04-01T08:45:00",
  "entryLatitude": 12.97, "entryLongitude": 77.59,
  "exitLatitude": 11.66, "exitLongitude": 78.14
}]
```

---

### GET `/api/highway-usage/user/{userId}/trips`
Without parameters: trips in progress, then the latest, 10 in total (`?limit=` up to 50). With `?month=2026-12`: all trips that began in that month, newest first.

**Success (200):**
```json
[{
  "id": 41, "vehicleNumber": "TN45 AB 1234", "vehicleType": "CAR",
  "highwayName": "Chennai-Bangalore Highway",
  "enteredAt": "2026-12-21T09:10:00", "leftAt": "2026-12-21T11:25:00",
  "distanceKm": 139.0, "ratePerKm": 2.50, "amount": 347.50, "billId": null,
  "fromKm": 12.0, "toKm": 151.0, "roadKm": 327.0
}]
```
`leftAt` is null while the vehicle is driving. `fromKm`, `toKm` and `roadKm` count in driving direction. They are null when the stored points are not on the road or do not fit the distance, as with old sample trips.

### GET `/api/highway-usage/user/{userId}/trips/months`
The months in which the user has trips, newest first.

**Success (200):** `["2027-01", "2026-12"]`

---

## 8. Location Tracking — `/api/locations`

### GET `/api/locations` — Recent 200 GPS Pings (Admin/Diagnostic)
**Success (200):** Array of up to 200 most recent LocationTracking records:
```json
[{
  "id": 1, "vehicleId": 5,
  "latitude": 12.9716, "longitude": 77.5946,
  "timestamp": "2026-04-01T10:30:00",
  "highwayId": 2, "distanceFromPrevious": 0.35,
  "isOnHighway": true, "speedKmH": 85.5,
  "status": "DRIVING", "routeName": "NH-44 Route"
}]
```

---

## 9. IoT Data Ingestion — `/api/iot`

### POST `/api/iot/data` — Receive GPS Ping
Called exclusively by the IoT Simulator. Needs the header `X-Device-Key` with the value of `IOT_API_KEY`; otherwise `401`. Triggers the full GPS processing pipeline.

```json
{
  "vehicleId": 5,
  "latitude": 12.9716, "longitude": 77.5946,
  "timestamp": "2026-04-01T10:30:00",
  "speedKmH": 85.5,
  "status": "DRIVING",
  "routeName": "NH-44 Route"
}
```

**What happens internally:** Validate → Find the highway → Distance along the road → Update the trip → Save GPS ping.

**Success (201):**
```json
{ "success": true, "message": "GPS data received and processed successfully", "locationId": 142 }
```

**Error Responses:**

| Code | Body |
|------|------|
| 400 | `{ "success": false, "message": "<runtime error>" }` |
| 400 | `{ "success": false, "message": "Validation failed", "errors": { "vehicleId": "must not be null" } }` |
| 500 | `{ "success": false, "message": "Internal Server Error: <message>" }` |

---

## 10. Wallets — `/api/wallets`

### GET `/api/wallets/user/{userId}`
**Success (200):**
```json
{
  "walletId": 1, "balance": 3450.75, "minimumBalance": 0.0,
  "createdAt": "2026-01-01T00:00:00",
  "lastUpdated": "2026-04-01T10:30:00",
  "inDeficit": false
}
```
**Errors:** `404` — empty body.

---

### POST `/api/wallets/user/{userId}/recharge-request` — Request Top-Up
```json
Request: { "amount": 500.0 }
```
**Success (200):**
```json
{
  "success": true,
  "message": "Recharge request submitted to admin for approval.",
  "upiReference": "UPI1714567890123"
}
```
**Errors:** `404 { "success": false, "message": "User not found" }`, or `400` with a message if the amount is missing, not a number, zero or less, over ₹1,00,000, or has more than 2 decimal places.

---

### GET `/api/wallets/user/{userId}/recharge-requests` — Recharge History
**Success (200):**
```json
[{
  "requestId": 1,
  "user": { "userId": 1, "name": "John Doe", "email": "john@example.com", "phoneNumber": "9876543210", "createdAt": "..." },
  "amount": 500.0, "status": "PENDING",
  "requestDate": "2026-04-01T10:00:00",
  "processedDate": null,
  "upiReference": "UPI1714567890123",
  "adminNotes": null
}]
```

---

### GET `/api/wallets/user/{userId}/transactions` — Wallet History
**Success (200):** the latest 100 movements, newest first. The balance is always the sum of all movements.
```json
[{ "id": 7, "userId": 1, "amount": -362.75, "balanceAfter": 3088.0,
   "type": "BILL", "reference": "bill-1", "createdAt": "2026-04-02T01:00:00" }]
```
`type` is `OPENING` (balance before history began), `RECHARGE`, `TOP_UP`, `BILL` or `SAMPLE` (from seed-wallets).

---

## 11. Bills — `/api/bills`

### GET `/api/bills/user/{userId}` — User's Bills
**Success (200):** Array of Bill objects for that user across all months.

---

### POST `/api/bills/{billId}/pay` — Pay Bill from Wallet
**Success (200):** `{ "success": true, "message": "Bill paid successfully!" }`

**Error Responses:**

| Code | Body |
|------|------|
| 404 | `{ "success": false, "message": "Bill not found." }` |
| 400 | `{ "success": false, "message": "Bill is already paid." }` |
| 400 | `{ "success": false, "message": "Insufficient wallet balance." }` |
| 400 | `{ "success": false, "message": "This bill was cancelled." }` |
| 400 | `{ "success": false, "message": "This bill repeats trips from another bill. An admin has to check it first." }` |

`status` is `PENDING`, `PAID`, `OVERDUE` (past its due date, can still be paid) or `VOID` (cancelled duplicate).

---

## 12. Notifications — `/api/notifications`

> ✅ **Correct base path: `/api/notifications`** — not `/api/user-notifications`

### GET `/api/notifications/user/{userId}` — All Notifications
**Success (200):** Array of UserNotification objects (newest first):
```json
[{
  "id": 1, "userId": 1,
  "title": "✅ Vehicle Add Request Approved",
  "message": "Your vehicle TN01AB1234 has been registered successfully.",
  "read": false,
  "createdAt": "2026-04-01T10:00:00"
}]
```

---

### GET `/api/notifications/user/{userId}/unread-count`
```json
Success (200): { "count": 3 }
```
> This is the endpoint polled every **30 seconds** by `NotificationBell.jsx` for the bell badge count.

---

### PUT `/api/notifications/{id}/read` — Mark One Read
**Success (200):** Updated UserNotification with `"read": true`.
**Errors:** `404` — empty body.

---

### PUT `/api/notifications/user/{userId}/read-all` — Mark All Read
```json
Success (200): { "marked": 5 }
```

---

## 13. Admin Operations — `/api/admin`

### GET `/api/admin/vehicles` — All Vehicles
Vehicles that wait for approval are in the list too, with `vehicleId` and `status` `null`. `place` is where the vehicle is, or was last, on a highway; it can be `null`.
```json
[{
  "vehicleId": 1, "vehicleNumber": "TN01AB1234", "vehicleType": "CAR", "status": "ACTIVE",
  "ownerName": "John Doe", "ownerEmail": "john@example.com",
  "driving": true, "lastSeen": "2027-01-01T10:00:00", "kmThisMonth": 128.0,
  "place": { "highwayName": "Chennai-Bangalore Highway", "km": 110.2, "roadKm": 327.1 },
  "alerts": [{ "id": 3, "type": "SUDDEN_DISCONNECTION", "description": "..." }],
  "request": { "id": 5, "type": "SELL", "since": "2027-01-01T09:00:00", "newOwner": "Jane Doe" }
}]
```

---

### GET `/api/admin/vehicles/{id}` — One Vehicle
`vehicle` is the entry of the list above. `trips` are those in progress, then the newest: 50, or `?trips=` up to 1000. They have the form of `/api/highway-usage/user/{userId}/trips`, and include trips of earlier owners. `speedKmH` is only there while the vehicle is driving. `lastTrip` says where to draw it: `from` and `to` are null if the place is unknown.
```json
{
  "vehicle": { "vehicleId": 1, "...": "..." }, "speedKmH": 62.4, "tollThisMonth": 106.00,
  "trips": [ ],
  "highways": [{ "highwayName": "Chennai-Bangalore Highway", "km": 346.2, "trips": 3 }],
  "lastTrip": { "highwayId": 4, "highwayName": "Chennai-Bangalore Highway", "from": [12.83, 79.70], "to": [12.75, 79.35] }
}
```
**Errors:** `404` — no such vehicle.

---

### POST `/api/admin/vehicles/{id}/pause` and `/resume`
A paused vehicle is not charged. If it drives on a highway, an `INACTIVE_VEHICLE` alert is raised; resuming closes it. The owner gets a notification. Calling it again changes nothing.

**Errors:** `404` — no such vehicle. `400` — the vehicle is scrapped.

---

### POST `/api/admin/seed-wallets`
```json
Success (200): { "message": "Wallet seeding complete!", "walletsUpdated": 12 }
```

---

### POST `/api/admin/populate-usage` — Seed Test Data
```json
Success (200): { "message": "Usage data population complete!", "recordsCreated": 50 }
```

---

### GET `/api/admin/bills?month=2026-12` — The Bills of a Month
Without `month`, those of the last month. Cancelled bills are left out. `months` are all months with bills, or with trips that are not billed yet.
```json
{
  "month": "2026-12", "months": ["2026-12", "2026-11"],
  "bills": [{
    "billId": 12, "userId": 2, "userName": "John Doe", "vehicleNumber": null, "month": "2026-12",
    "amount": 553.50, "balance": 1842.50, "status": "PENDING", "duplicate": false, "dueDate": "2027-01-16",
    "paysAt": "2027-01-02T00:30:00", "tried": false, "remindedAt": null, "paidAt": null,
    "highways": [{ "highwayName": "Chennai-Bangalore Highway", "km": 177.0, "amount": 385.50 }]
  }]
}
```
- `vehicleNumber` is null if the bill covers all vehicles of the user.
- `paysAt` is when the automatic payment takes the money. It is null if that failed already (`tried`), or if the wallet will not hold enough for it after the bills before it.
- `duplicate` bills are unpaid and have no trips of their own, because an old version billed trips twice. They are never collected.

### GET `/api/admin/users/{userId}/bills` — The Bills of a User
`{ "userId": 2, "userName": "John Doe", "bills": [ ] }` with the same entries, newest month first and with cancelled bills. **Errors:** `404`.

---

### GET `/api/admin/bills/unbilled?month=2026-12` — Preview
Who would get a bill if the month was billed now: `amount` on one bill, or a bill for each vehicle.
```json
[{ "userId": 3, "userName": "Jane Doe", "amount": 152.20, "vehicles": [{ "number": "TN01AB1234", "amount": 152.20 }] }]
```

### POST `/api/admin/bills` — Create Bills
**Request:** `{ "month": "2026-12", "perVehicle": false }`. All trips of the month that are on no bill yet are billed, so calling it again creates nothing.
**Success (200):** `{ "created": 2, "amount": 214.60, "failed": 0 }`
**Errors:** `400` if the month is missing or not over yet.

---

### POST `/api/admin/bills/{billId}/collect`
Takes the amount from the wallet, as if the user had paid, and sends the user a notification. **Errors:** `404`, or `400` if the wallet does not hold enough, or the bill is paid, cancelled or a duplicate.

### POST `/api/admin/bills/{billId}/void`
Cancels a duplicate. Any other bill is refused with `400`.

---

### GET `/api/admin/requests` — Everything That Waits for an Admin
**Success (200):** recharges, then vehicle requests, profile requests, open alerts (latest 200) and failed payments, each newest first. Empty fields are left out.
```json
[{ "kind": "RECHARGE", "id": 4, "since": "2026-12-31T18:20:00", "userName": "John Doe",
   "details": { "amount": 500.0, "upiReference": "UPI1714567890123", "balance": 1842.5 } }]
```

| `kind` | `id` belongs to | `details` |
|---|---|---|
| `RECHARGE` | recharge request | `amount`, `upiReference`, `balance` |
| `VEHICLE` | vehicle request | `type`, `vehicleNumber`, `vehicleType`, `newNumber`, `newType`, `reason`; `vehicles` (how many the user has) for ADD; `newOwner` and `notBilled` for SELL |
| `PROFILE` | profile request | the ProfileUpdateRequest |
| `ALERT` | alert | `type`, `vehicleNumber`, `description`, `occurrences`, `firstSeen` |
| `PAYMENT` | bill | `amount`, `month`, `dueDate`, `overdue`, `balance` |

A bill is listed if it is overdue or the automatic payment failed. After a reminder it is left out for 7 days.

---

### POST `/api/admin/bills/{billId}/remind`
Sends the user a notification with the amount, the due date and what is missing in the wallet.

**Success (200):** `{ "success": true, "message": "The user was reminded." }`
**Errors:** `404`, or `400` if the bill is paid or cancelled, has no trips, or a reminder was sent in the last 24 hours.

---

### POST `/api/admin/wallets/recharge-requests/{id}/{action}`
`action` = `approve` or `decline`. The user gets a notification either way, with the note if there is one.
```json
Request (optional): { "adminNotes": "Payment found." }
```

**Success (200):**
```json
{ "success": true, "message": "Request approved and wallet updated.", "balance": 2342.5 }
// or
{ "success": true, "message": "Request declined." }
```

**Error Responses:**

| Code | Body |
|------|------|
| 404 | `{ "success": false, "message": "Request not found." }` |
| 400 | `{ "success": false, "message": "Request is already processed." }` |
| 400 | `{ "success": false, "message": "Invalid action." }` |

---

### POST `/api/admin/wallets/user/{userId}/topup` — Manual Top-Up
The user gets a notification.
```json
Request:  { "amount": 1000.0 }
Success:  { "success": true, "message": "₹1000.00 added to user wallet successfully." }
Errors:   404 { "success": false, "message": "User not found." }
          400 for the same invalid amounts as a recharge request
```

---

## 15. Simulator Endpoints (Port 8082)

Only reachable from the same computer. The main website may read them; only the simulator's own dashboard may change anything.

### POST `/api/simulation/start-all` and `/stop-all`
```json
{ "success": true, "started": 28, "message": "28 vehicle(s) started." }
{ "success": true, "stopped": 30, "message": "30 vehicle(s) stopped." }
```

### POST `/api/simulation/vehicles/{id}/{action}`
`action`: `start`, `stop`, `lose-signal`, `restore-signal`, `jump` or `detour`. Answers `{ "success", "message" }`; `400` if it is not possible right now, `404` for an unknown vehicle or action.

### GET `/api/simulation/status`
`problem` is `null` while everything works.
```json
{
  "activeCount": 2, "parkedCount": 1, "activeVehicleIds": [3, 5], "totalVehicles": 3,
  "waitingPings": 0, "problem": null
}
```

### GET `/api/simulation/vehicles`
`timestamp` is `null` while the device sends nothing.
```json
[{
  "vehicleId": 3, "vehicleNumber": "TN01AB1234", "vehicleType": "CAR", "ownerName": "User #2",
  "iotStatus": "RUNNING", "signalLost": false,
  "latitude": 12.9791, "longitude": 79.9629, "speedKmH": 46.2, "status": "DRIVING",
  "routeName": "Chennai-Bangalore Highway", "routeKm": 68.3, "routeLengthKm": 327.1,
  "isOnHighway": true, "timestamp": "2026-12-30T22:03:23"
}]
```

### GET `/api/iot/live-locations`
Vehicles whose device is on and has a signal. No page uses it at the moment. Fields as in a GPS ping (section 9).

### GET, PUT `/api/iot/settings`, POST `/api/iot/settings/reset`
```json
{
  "trips": { "checkSeconds": 30, "startChance": 0.1, "breakChance": 0.02, "resumeChance": 0.2 },
  "intervals": { "moveMs": 500, "sendMs": 2000, "saveMs": 5000 },
  "driving": { "minKmH": 40, "maxKmH": 80, "trafficMinKmH": 5, "trafficMaxKmH": 30,
               "trafficChance": 0.15, "stopChance": 0.05, "detourChancePerMinute": 0.02 }
}
```
`PUT` needs all fields, and answers `400` with a reason if a value is not allowed.

---

## 🔢 HTTP Status Code Reference

| Code | When |
|------|------|
| `200 OK` | GET / PUT success |
| `201 Created` | POST creates a new record |
| `204 No Content` | DELETE success or no-op |
| `400 Bad Request` | Validation failure, missing fields, business rule violation |
| `401 Unauthorized` | Not logged in, or login incorrect |
| `403 Forbidden` | Logged in but not allowed, or the `X-XSRF-TOKEN` header is missing |
| `404 Not Found` | Entity ID does not exist |
| `500 Internal Server Error` | Unexpected exception |

---

## 🧪 Quick End-to-End Test Sequence

```
1. POST /api/auth/login (as admin), then POST /api/users → Create a user
2. POST /api/highways                           → Create a highway
3. POST /api/admin/seed-wallets                 → Initialize wallets
4. POST /api/vehicle-requests                   → Submit ADD request
5. PUT  /api/vehicle-requests/1/approve         → Admin approves
6. POST /api/iot/data                           → First GPS ping
7. POST /api/iot/data (different coordinates)   → Second GPS ping
8. GET  /api/admin/vehicles/1                   → Check distance
9. GET  /api/wallets/user/1                     → Check wallet deduction
10. GET /api/notifications/user/1               → Check notifications
```

---

*API Reference — Smart Highway Tolling System*
*Maintained by Albert J — [albertcyse@gmail.com](mailto:albertcyse@gmail.com)*
