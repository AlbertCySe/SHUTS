# ✨ Features Deep Dive
### Smart Highway Usage-Based Tolling System

> **Back to:** [README.md](../README.md) | **Related:** [API Reference](API_REFERENCE.md) · [Database Schema](DATABASE_SCHEMA.md) · [Project Structure](PROJECT_STRUCTURE.md)

---

## Feature 1: GPS Simulator

A separate Spring Boot application (`iot-simulator/`, port 8082) with its own H2 database. It behaves like GPS devices in vehicles.

```
Every minute    vehicles, highways and road shapes ← main backend
Every 500 ms    each running vehicle drives on along its road
Every 2 s       a ping per vehicle is recorded → queue → POST /api/iot/data
Every 5 s       route and kilometre of each vehicle are saved for the next start
```

- **Same roads as the tolls:** routes are the backend's own highways, in both directions.
- **No teleporting:** a trip begins where the last one ended, also after a restart.
- **Backend down:** pings wait in the queue and are sent later in the order they were recorded.
- **Settings:** speeds, chances and intervals can be changed in the dashboard and work at once.

**Scenarios**, for one vehicle (dashboard → Track):

| Button | What happens in the main backend |
|---|---|
| **Stop** | The vehicle parks 300 m off the road, so its trip ends |
| **Lose signal** | Nothing is sent. After 30 minutes the trip ends and an alert "GPS signal lost" is raised. If the signal returns earlier, the gap is charged |
| **Impossible jump** | The vehicle appears up to 30 km away. This is not charged and raises an alert "Impossible jump" |
| **Leave highway** | A detour of 2 km. The trip ends, and a new one begins after the return |
| **Start** on a deactivated or scrapped vehicle | It drives, is not charged, and raises an alert "Inactive vehicle driving" |

> 💡 **Viva Point:** *"If the main backend restarts while vehicles are driving, no toll is lost. The simulator keeps the GPS data and sends it afterwards, and the backend charges by the time recorded in the ping, not by when it arrives."*

---

## Feature 2: Highway Detection on the Real Road

**Classes:** `HighwayDetectionService`, `Road`, `RoadFinder`

Each highway has the shape of its real road, stored in `highway_paths` as one line of points per driving direction. A vehicle is on a highway when it is within **50 m** of a line. If several highways are that close, it stays on the one it is on, otherwise the nearest wins.

**Where the shape comes from**, when an admin adds a highway:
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
| Highway that does not charge | treated as if it were not there; trips end when an admin stops charging |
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
rate = highway.rateFor(vehicleType)   // one price for each type, stored when the trip begins
toll = distance_km × rate              // charged with the monthly bill, not while driving
```

---

## Feature 6: GPS Alerts

**Classes:** `AlertService`, `AlertController`, page `Requests.jsx`

| Type | Meaning | Severity |
|---|---|---|
| `INACTIVITY_ON_HIGHWAY` | Not moving on a highway for 30 minutes | MEDIUM |
| `SUDDEN_DISCONNECTION` | Silent for 30 minutes in the middle of a trip | MEDIUM |
| `SUSPICIOUS_DISTANCE` | Moved faster than 200 km/h | MEDIUM |
| `INACTIVE_VEHICLE` | Deactivated or scrapped, but driving on a highway | HIGH |

A vehicle has at most one open alert of each type. If the problem returns more than 30 minutes later, the alert counts it, and from the third time it is HIGH. Admins see open alerts on the Requests page (`/admin`) and close them there, one by one or all at once. Users are not notified.

---

## Feature 7: Smart Request & Admin Approval Workflow

**Class:** `com.highway.tolling.service.VehicleRequestService`

```java
public VehicleRequest submit(Map<String, String> body);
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
| `SELL` | `vehicle.setUser(buyer)` → `vehicleRepository.save(vehicle)`. The seller enters the buyer's email |
| `SCRAP` | `vehicle.setStatus("SCRAPPED")` → `vehicleRepository.save(vehicle)` |
| `DEACTIVATE` | `vehicle.setStatus("INACTIVE")` → `vehicleRepository.save(vehicle)` ("Pause" on the page) |
| `ACTIVATE` | `vehicle.setStatus("ACTIVE")` → `vehicleRepository.save(vehicle)` ("Use again" on the page) |
| `MODIFY` | Update `vehicle_number` and/or `vehicle_type` → `vehicleRepository.save(vehicle)` |

After any approval or rejection: `userNotificationRepository.save(new UserNotification(userId, title, message))` — the message includes the admin notes verbatim. After a sale, the buyer gets a message too.

**Profile update approval class:** `ProfileUpdateRequestService` — same pattern, updates `user.name`, `user.email`, and/or `user.phoneNumber` on approval. Email and phone number must be valid and not belong to someone else, when asked and when approved.

---

## Feature 8: Monthly Billing Scheduler

**Class:** `com.highway.tolling.scheduler.MonthlyBillingScheduler`

```java
@Scheduled(cron = "0 30 0 1 * ?")   // 00:30 on the 1st of every month
public void generateMonthlyBills();

public Result generateBillsForAllUsers(YearMonth month);      // Result = bills created, their sum, and failed
public Result generateBillsForAllVehicles(YearMonth month);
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

### The admin's Billing page

**Classes:** `AdminBillService`, `AdminBillController`, page `AdminBilling.jsx`

It shows the bills of a month with the wallet balance of each person, what was paid and what is still open. "See bills" on the Users page shows all bills of one user instead. The admin can:

- create the bills of a month, one for each person or vehicle, after seeing who would pay what. This is also possible for an earlier month, for example if the backend was not running on the 1st.
- collect a bill from the wallet at once instead of waiting a day. The user gets a notification.
- send a reminder if the wallet holds too little or the bill is overdue, at most one a day.
- cancel a duplicate from an old version.

"Paid tomorrow" is only shown if the wallet covers the bill together with the earlier bills of the same person, which are taken first.

---

## Feature 9: Real-Time Notification Bell

**Frontend component:** `layout/NotificationBell.jsx`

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
NotificationBell.jsx polling: GET /api/notifications/user/{id}/unread-count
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
**Controllers:** `WalletRechargeController`
**Admin endpoint:** `POST /api/admin/wallets/recharge-requests/{id}/{action}` where `action` = `approve` or `decline`, with an optional note for the user

---

## The admin's first page

**Classes:** `AdminRequestService`, `AdminRequestController`, page `Requests.jsx`

Everything that waits for an admin is one list: recharges, vehicle requests, profile changes, GPS alerts and failed payments. Each entry shows what is needed to decide, for example the balance before and after a recharge, or what a seller still has to pay.

A payment has failed if the bill is overdue or the wallet held too little for the automatic payment. The admin can remind the user, who then gets a notification with the missing amount. If the bill is still unpaid after a week, it is on the list again.

---

## Managing users

**Classes:** `AdminUserService`, `AdminUserController`, page `Users.jsx`

The admin sees every user with wallet balance, vehicles and unpaid bills, and can filter by overdue bill, a wallet that is too low for the bills, or blocked accounts. From there the admin can:

- add money that was received outside the app
- add a user or change name, email and phone number
- create a link with which the user sets a password (valid once, for 24 hours)
- block an account. The user is logged out at once and cannot log in until it is unblocked. Trips are still charged. Blocking replaces deleting, which would leave trips and bills without an owner.

The user gets a notification about money and changed details.

---

## Feature 11: Data Governance Architecture

The entire system enforces a **read-then-request** pattern for users:

| Sensitive Action | Direct Edit Allowed? | Required Path |
|-----------------|---------------------|---------------|
| Add a vehicle | ❌ | `POST /api/vehicle-requests` with `requestType: ADD` |
| Sell a vehicle | ❌ | `POST /api/vehicle-requests` with `requestType: SELL` |
| Scrap a vehicle | ❌ | `POST /api/vehicle-requests` with `requestType: SCRAP` |
| Pause a vehicle | ❌ | `POST /api/vehicle-requests` with `requestType: DEACTIVATE` |
| Use a paused vehicle again | ❌ | `POST /api/vehicle-requests` with `requestType: ACTIVATE` |
| Modify vehicle details | ❌ | `POST /api/vehicle-requests` with `requestType: MODIFY` |
| Change name/email/phone | ❌ | `POST /api/profile-requests` |
| Add wallet balance | ❌ | `POST /api/wallets/user/{id}/recharge-request` |

Every one of these flows through an admin approval queue before any data is actually changed.

> 💡 **Viva Point:** *"I enforced data governance at the service layer, not just the UI layer. Even if someone bypassed the frontend and sent a direct API request, the backend service still routes the change through the approval workflow."*

---

## Feature 12: Optimized Paging & Filtering

**Backend:** Spring Data JPA `Pageable` interface. Repository methods return `Page<T>` with content, total count, and page metadata.

**Frontend:** `ui/PickTable` shows long lists in steps of 50, and `ui/Filters` and the search field of `layout/AdminPage` narrow them down.

**Why it matters:** Without paging, `GET /api/vehicles` could return thousands of records in one response, causing the browser to hang and the network request to timeout. With `?page=0&size=20`, each request returns exactly 20 records regardless of total count.

---

## Feature 13: Demo Mode

Anyone can try SHUTS without a database: the Spring profile `demo` uses a file database in `demo-data/` and fills it once with highways, people, trips, bills and open requests (`demo/DemoData.java`, settings in `application-demo.properties`).

Its logins are public, so the backend refuses to start in demo mode when it could be reached from outside or uses another database. `GET /api/auth/demo` gives the logins to the login page; outside demo mode it is empty.

---

## Feature 14: Managing Vehicles

The admin page Vehicles lists every vehicle with what it is doing now: driving, parked, paused, waiting for approval, or with a GPS problem. Backend: `AdminVehicleService` and `VehicleService`. Words on the page: `frontend/src/services/adminVehicles.js`.

- **Pause** stops charging, for a vehicle that is off the road. A running trip ends at the next GPS ping. If the vehicle keeps driving on a highway, an `INACTIVE_VEHICLE` alert appears; **Resume** closes it.
- **Add** registers a vehicle for a user without a request.
- The owner is notified of all three.
- **Map and trips** opens the page of one vehicle. The map (`ui/RoadMap.jsx`) is drawn from the road stored for the highway, so no map service learns where vehicles are.
- Vehicles are not deleted, because their trips and bills belong to them. The number and type change through a request of the owner.

---

*Features Deep Dive — Smart Highway Tolling System*
*Maintained by Albert J — [albertcyse@gmail.com](mailto:albertcyse@gmail.com)*
