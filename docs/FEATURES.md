# ✨ Features Deep Dive
### Smart Highway Usage-Based Tolling System

> **Back to:** [README.md](../README.md) | **Related:** [API Reference](API_REFERENCE.md) · [Database Schema](DATABASE_SCHEMA.md) · [Project Structure](PROJECT_STRUCTURE.md)

---

## Feature 1: Dual-Mode IoT Simulation Engine

### Mode A — Integrated Engine
Runs inside the main Spring Boot application alongside everything else. Simplest mode — no extra setup.

### Mode B — Standalone Simulator (Primary Mode)
A fully separate Spring Boot application (`iot-simulator/`) on Port 8082 with its own embedded H2 database. This is the production-realistic mode.

**Startup sequence:**
```
1. @PostConstruct: initializeAllVehicles() fires on simulator boot
2. fetchVehiclesFromMainBackend() → GET http://localhost:8080/api/vehicles
3. syncLocalDbWithMainBackend() → reconcile H2 simulated_vehicles with MySQL vehicles
4. Each vehicle gets a route assigned via RouteFetchService
5. @Scheduled tick fires every {movementTickIntervalMs} milliseconds
6. simulateMovement() advances every RUNNING vehicle one waypoint
7. IoTBroadcasterService.broadcastLocation() → POST http://localhost:8080/api/iot/data
```

**Class:** `com.highway.iot.service.RouteSimulatorService`

```java
@PostConstruct
public void initializeAllVehicles();

@Scheduled(fixedDelayString = "#{@simulatorSettingsService.settings.movement.movementTickIntervalMs}")
public void simulateMovement();

private List<Map<String, Object>> fetchVehiclesFromMainBackend();
private void syncLocalDbWithMainBackend(List<Map<String, Object>> mainVehicles);
public List<Map<String, Object>> getAllCurrentLocations();
public Map<String, Object> getCurrentLocation();
```

**Dynamic tick interval:** The `@Scheduled` annotation uses a Spring Expression Language (SpEL) expression `#{@simulatorSettingsService.settings.movement.movementTickIntervalMs}` — this means the tick speed can be changed at runtime via the Settings API without restarting the simulator.

**Offline resilience:** `OfflineStorageService` buffers GPS payloads locally if the main backend is unreachable, then flushes them when connectivity is restored. No GPS data is lost during a temporary backend restart.

**Real-road routes:** `RouteFetchService` attempts to use OSRM (Open Source Routing Machine) for real road-snapped waypoints. If OSRM is unreachable, it falls back to straight-line interpolation between start and end coordinates.

> 💡 **Viva Point:** *"The standalone simulator has offline buffering — if the main backend restarts mid-simulation, no GPS data is lost. This mirrors how real IoT hardware handles intermittent connectivity."*

---

## Feature 2: Highway Detection on the Real Road

**Classes:** `HighwayDetectionService`, `Road`, `RoadFinder`

Each highway has the shape of its real road, stored in `highway_paths` as one line of points per driving direction. A vehicle is on a highway when it is within **50 m** of a line. If several highways are that close, it stays on the one it is on, otherwise the nearest wins.

**Where the shape comes from**, when an admin adds a highway or moves its ends:
1. `roads.json`, which has the 25 sample highways and needs no internet
2. the OSRM route server (`ROUTING_URL`), which only receives the two end points
3. otherwise a straight line is used, and Admin → Highways shows **Find road** to try again

Road data © OpenStreetMap contributors (ODbL).

> 💡 **Viva Point:** *"A box around the two ends of a diagonal highway is mostly empty land, so it would charge vehicles 100 km away. We compare with the real road. In a test that replays a recorded road with GPS noise, the charged distance is within 2% when the vehicle reports often enough to show every turn."*

---

## Feature 3: Haversine Distance Calculation

**Class:** `com.highway.tolling.service.DistanceCalculatorService`

```java
public double calculateDistance(double lat1, double lon1, double lat2, double lon2);
```

**The formula:**
```
Δlat = lat2 - lat1 (in radians)
Δlon = lon2 - lon1 (in radians)

a = sin²(Δlat/2) + cos(lat1) × cos(lat2) × sin²(Δlon/2)
c = 2 × atan2(√a, √(1-a))
distance = R × c    where R = 6371 km (Earth's mean radius)
```

**Why Haversine and not Euclidean?**
- Euclidean distance: `√((lat2-lat1)² + (lon2-lon1)²)` — treats the Earth as flat
- Haversine: accounts for Earth's spherical curvature
- For a 100 km highway, Euclidean error can be several km. Haversine keeps it under 0.5%
- GPS coordinates are normalized to 6 decimal places (~11 cm precision) before calculation

**Used by:** `Road`, which adds up these distances between the points of a highway, and `HighwayStateProcessor`. Tolls use the distance **along the road**, so a bend between two pings is counted.

> 💡 **Viva Point:** *"The Haversine Formula gives us the great-circle distance — the shortest path along the Earth's surface. For highway tolling over tens or hundreds of km, this is significantly more accurate than flat-plane Euclidean distance."*

---

## Feature 4: Highway State Processor — The Session State Machine

**Class:** `com.highway.tolling.service.HighwayStateProcessor`

This is the most architecturally important service. It determines what action to take based on the vehicle's previous state and current detection result.

It remembers one `vehicle_state` row per vehicle, so a ping does not load the history.

| Before | Now | Action |
|---|---|---|
| Off highway | On highway X | Remember the entry point. The trip is saved after 0.2 km, charged from the entry point |
| On X | On X | Add the distance along the road |
| On X | Off | End the trip at the last place on X |
| On X | On Y | End the trip on X and enter Y |

**Limits:**

| Rule | Value |
|---|---|
| On the road | within 50 m of the road line |
| GPS drift | up to 2 pings in a row may be 50 to 200 m off without ending the trip |
| Shortest trip | 0.2 km; less counts as crossing the highway and is free |
| Standing still | moves under 0.05 km are not counted until they add up |
| Impossible jump | faster than 200 km/h: not charged, raises an alert |
| Silence | after 30 minutes the trip ends where the vehicle was last seen |
| Inactive or scrapped vehicle | location stored, not charged, raises an alert |

Late or repeated pings are stored but not charged. The stretch between the last ping on a highway and the first one off it is not charged, because where the vehicle left is unknown.

---

## Feature 5: Automated Toll Pipeline

**Class:** `com.highway.tolling.service.IoTIdentificationService`

**Pipeline for one GPS ping, in one transaction:**
```
1. Lock the vehicle, so its pings are handled one after the other
2. Check the timestamp and round the coordinates
3. HighwayStateProcessor.process(vehicle, ping)
   → which highway, distance along the road, trip updated, alerts raised
4. Save the ping in location_tracking
```

**Toll formula:**
```
distance_km = distance along the road between two places on it
rate = highway.rateFor(vehicleType)   // CAR/BIKE/TRUCK (BUS uses TRUCK rate), stored when the trip begins
toll = distance_km × rate              // charged with the monthly bill, not while driving
```

---

## Feature 6: GPS Alerts

**Classes:** `AlertService`, `AlertController`, page `AdminAlerts.jsx`

| Type | Meaning | Severity |
|---|---|---|
| `INACTIVITY_ON_HIGHWAY` | Not moving on a highway for 30 minutes | MEDIUM |
| `SUDDEN_DISCONNECTION` | Silent for 30 minutes in the middle of a trip | MEDIUM |
| `SUSPICIOUS_DISTANCE` | Moved faster than 200 km/h | MEDIUM |
| `INACTIVE_VEHICLE` | Deactivated or scrapped, but driving on a highway | HIGH |

A vehicle has at most one open alert of each type. If the problem returns more than 30 minutes later, the alert counts it, and from the third time it is HIGH. Admins see open alerts at `/admin/alerts` and close them there. Users are not notified.

---

## Feature 7: Smart Request & Admin Approval Workflow

**Class:** `com.highway.tolling.service.VehicleRequestService`

```java
public VehicleRequest submit(VehicleRequest request);
public List<VehicleRequest> getAll();
public List<VehicleRequest> getByUser(Long userId);
public long getPendingCount();
public VehicleRequest approve(Long requestId, String adminNotes);
public VehicleRequest reject(Long requestId, String adminNotes);
```

**What `approve()` executes per request type:**

| Type | Code Executed |
|------|--------------|
| `ADD` | `vehicleRepository.save(new Vehicle(requestedNumber, requestedType, user))` |
| `SELL` | `vehicle.setUser(newOwner)` → `vehicleRepository.save(vehicle)` |
| `SCRAP` | `vehicle.setStatus("SCRAPPED")` → `vehicleRepository.save(vehicle)` |
| `DEACTIVATE` | `vehicle.setStatus("INACTIVE")` → `vehicleRepository.save(vehicle)` |
| `MODIFY` | Update `vehicle_number` and/or `vehicle_type` → `vehicleRepository.save(vehicle)` |

After any approval or rejection: `userNotificationRepository.save(new UserNotification(userId, title, message))` — the message includes the admin notes verbatim.

**Profile update approval class:** `ProfileUpdateRequestService` — same pattern, updates `user.name`, `user.email`, and/or `user.phoneNumber` on approval.

---

## Feature 8: Monthly Billing Scheduler

**Class:** `com.highway.tolling.scheduler.MonthlyBillingScheduler`

```java
@Scheduled(cron = "0 30 0 1 * ?")   // 00:30 on the 1st of every month
public void generateMonthlyBills();

public Result generateBillsForAllUsers();      // Result = bills created and failed
public Result generateBillsForAllVehicles();
public Optional<Bill> generateBillForUser(Long userId, YearMonth month);
public List<Bill> generateBillsForVehicle(Long vehicleId, YearMonth month);   // one per owner
```

**Cron expression breakdown:**
```
"0 30 0 1 * ?"
 │ │  │ │ │ └── Day of week: any
 │ │  │ │ └──── Month: every month
 │ │  │ └────── Day of month: 1st
 │ │  └──────── Hour: 0 (midnight)
 │ └─────────── Minute: 30
 └───────────── Second: 0
```

**Duplicate-bill protection:** `BillService` creates the bill, then claims the trips that no bill has charged yet (`UPDATE highway_usage SET bill_id = ... WHERE bill_id IS NULL ...`) in the same transaction. If nothing was claimed, no bill is kept.

**Deduction companion:** `BillDeductionScheduler` runs every hour. It tries once to pay each bill older than 24 hours from the wallet, notifies the user if the balance is too low, and marks unpaid bills past their due date as `OVERDUE`.

---

## Feature 9: Real-Time Notification Bell

**Frontend component:** `components/Header.jsx`

```javascript
// Polling logic (simplified):
useEffect(() => {
  const interval = setInterval(async () => {
    const res = await getRequest(`/notifications/user/${userId}/unread-count`);
    setUnreadCount(res.data.count);
  }, 30000);   // Every 30 seconds
  return () => clearInterval(interval);
}, [userId]);
```

**Full notification path:**
```
Admin clicks "Approve" or "Reject"
    ↓
VehicleRequestService.approve() / reject()
    ↓
UserNotificationRepository.save(notification)
    ↓  (up to 30 seconds later)
Header.jsx polling: GET /api/notifications/user/{id}/unread-count
    ↓
Badge count updates on bell icon
    ↓
User clicks bell → GET /api/notifications/user/{id}
    ↓
Notification list shows, including admin notes in the message
    ↓
PUT /api/notifications/user/{id}/read-all  (on dropdown open)
```

---

## Feature 10: Wallet Recharge System

Users cannot directly add money to their wallet. They submit a `WalletRechargeRequest` that includes the amount and a simulated UPI reference. The Admin reviews and either approves (balance is credited) or declines (no change).

**This follows the same governance pattern** as vehicle lifecycle requests — no user can unilaterally modify their financial balance.

**Models involved:** `WalletRechargeRequest`, `RechargeStatus` enum
**Controllers:** `WalletController` (user-facing), `AdminController` (admin approval)
**Admin endpoint:** `POST /api/admin/wallets/recharge-requests/{id}/{action}` where `action` = `approve` or `decline`

---

## Feature 11: Data Governance Architecture

The entire system enforces a **read-then-request** pattern for users:

| Sensitive Action | Direct Edit Allowed? | Required Path |
|-----------------|---------------------|---------------|
| Add a vehicle | ❌ | `POST /api/vehicle-requests` with `requestType: ADD` |
| Sell a vehicle | ❌ | `POST /api/vehicle-requests` with `requestType: SELL` |
| Scrap a vehicle | ❌ | `POST /api/vehicle-requests` with `requestType: SCRAP` |
| Deactivate a vehicle | ❌ | `POST /api/vehicle-requests` with `requestType: DEACTIVATE` |
| Modify vehicle details | ❌ | `POST /api/vehicle-requests` with `requestType: MODIFY` |
| Change name/email/phone | ❌ | `POST /api/profile-requests` |
| Add wallet balance | ❌ | `POST /api/wallets/user/{id}/recharge-request` |

Every one of these flows through an admin approval queue before any data is actually changed.

> 💡 **Viva Point:** *"I enforced data governance at the service layer, not just the UI layer. Even if someone bypassed the frontend and sent a direct API request, the backend service still routes the change through the approval workflow."*

---

## Feature 12: Optimized Paging & Filtering

**Backend:** Spring Data JPA `Pageable` interface. Repository methods return `Page<T>` with content, total count, and page metadata.

**Frontend hook:** `hooks/usePagination.js`
```javascript
// Returns: { currentPage, totalPages, paginatedData, goToPage }
// Used by: AdminUsersTable, AdminVehiclesTable, TollHistory, BillsTable
```

**Frontend component:** `components/Paginator.jsx`
```jsx
// Props: currentPage, totalPages, onPageChange
// Renders: prev/next buttons + page number buttons
```

**Why it matters:** Without paging, `GET /api/vehicles` could return thousands of records in one response, causing the browser to hang and the network request to timeout. With `?page=0&size=20`, each request returns exactly 20 records regardless of total count.

---

## Feature 13: GitHub Pages Static Deployment

A separate build configuration exists for showcasing the frontend as a static site.

**File:** `frontend/vite.config.github.js`
```javascript
export default defineConfig({
  base: './',                       // Relative paths — required for GitHub Pages subdirectory
  build: {
    outDir: '../docs/main-app'      // Output to docs/ for GitHub Pages to serve
  }
})
```

**Build command:**
```bash
npm run build -- --config vite.config.github.js
```

**SPA routing fix:** A custom `docs/404.html` redirects all unknown paths back to `index.html` via a query string trick, allowing React Router to handle client-side navigation correctly on GitHub Pages.

> This feature has no impact on the local development workflow — it only affects the static showcase build.

---

*Features Deep Dive — Smart Highway Tolling System*
*Maintained by Albert J — [albertcyse@gmail.com](mailto:albertcyse@gmail.com)*
