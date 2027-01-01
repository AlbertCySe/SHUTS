# 🧪 Testing Guide
### Smart Highway Usage-Based Tolling System

> **Back to:** [README.md](../README.md) | **Related:** [API Reference](API_REFERENCE.md) · [Troubleshooting](TROUBLESHOOTING.md)

---

## 📌 Before You Start Testing

### Prerequisites Checklist

Before running any test, ensure the following:

| Requirement | How to Verify |
|-------------|--------------|
| MySQL is running | Open `services.msc` (Windows) — MySQL80 should show "Running" |
| Backend is started | Terminal shows `Started TollingSystemApplication` |
| Frontend is running | http://localhost:3000 loads the home page |
| Database is seeded | At least one highway exists in the `highways` table |

### Recommended Testing Order

Always follow this order — each scenario builds on the previous one:

```
Scenario 1 → Registration Flow        (creates users and vehicles)
Scenario 2 → IoT Simulation Flow      (requires approved vehicles from Scenario 1)
Scenario 3 → Tolling & Billing Flow   (requires active simulation from Scenario 2)
Scenario 4 → Fraud Detection Flow     (requires running simulation to stop)
Scenario 5 → Smart Request Workflow   (requires existing vehicles from Scenario 1)
Scenario 6 → Profile Update Request   (requires existing users from Scenario 1)
```

---

## 🧪 Scenario 1: The Registration Flow

**What This Tests:** Admin approval queue, wallet auto-seeding, vehicle lifecycle kickoff.

### Pre-Conditions
- Backend and frontend are running
- At least one highway has been created via `POST /api/highways`
- No user account exists yet (fresh test) or you are creating a new one

### Steps

**Step 1.1 — Create a User**
```
1. Open http://localhost:3000
2. Navigate to the "Users" page from the navigation menu
3. Click "Add User" or the equivalent button
4. Fill in the form:
   - Name: Test User
   - Email: test@example.com
   - Phone: 9876543210
5. Submit the form
```
**Expected:** A new user row appears in the users table. A record is created in the `users` MySQL table.

---

**Step 1.2 — Submit a Vehicle ADD Request**
```
1. Navigate to the "Vehicles" page
2. Click "New Request" or "Register Vehicle"
3. Fill in the request form:
   - Request Type: ADD
   - Vehicle Number: TN01TEST01
   - Vehicle Type: CAR
   - User ID: (the ID of the user you just created)
   - Reason: "Initial registration for testing"
4. Submit the request
```
**Expected:** A pending request appears. No vehicle is added to the main vehicle list yet. A record is created in the `vehicle_requests` table with `status = PENDING`.

---

**Step 1.3 — Admin Approves the Request**
```
1. Navigate to the "Admin Dashboard"
2. Find the "Pending Vehicle Requests" section
3. Locate the ADD request for TN01TEST01
4. Click "Approve"
5. In the notes field, type: "Test vehicle approved for demo"
6. Confirm approval
```
**Expected Results:**
- The request status changes to `APPROVED`
- The vehicle TN01TEST01 appears in the main vehicles list
- A notification is created for the user in `user_notifications`
- The user's notification bell shows a new unread badge

---

**Step 1.4 — Verify Wallet Creation**
```
1. Navigate to the User Dashboard for the test user
2. Check the wallet balance section
```
**Expected:** The wallet exists since registration, with a balance of ₹0.00.

---

**Step 1.5 — Verify Notification Delivery**
```
1. Click the notification bell icon in the top navigation bar
2. Open the notification dropdown
```
**Expected:** A notification appears saying the ADD request was approved, including the admin notes "Test vehicle approved for demo".

### ✅ Pass Criteria

| Check | Expected |
|-------|---------|
| Vehicle appears in list | ✅ After approval only |
| Wallet created at registration | ✅ With ₹0.00 |
| Notification delivered to user | ✅ With admin notes included |
| Request status in DB | ✅ `APPROVED` |

---

## 🧪 Scenario 2: The IoT Simulation Flow

**What This Tests:** Standalone simulator vehicle sync, live GPS telemetry, real-time dashboard updates.

### Pre-Conditions
- Scenario 1 completed — at least one Admin-approved vehicle exists
- Main backend is running on Port 8080

### Steps

**Step 2.1 — Launch the Standalone IoT Simulator**
```
1. Open a new terminal window (keep the main backend running)
2. Navigate to: iot-simulator/
3. Run: run-simulator.bat
4. Wait for the simulator backend to start (takes ~10 seconds)
5. The GPS Telemetry Dashboard should open automatically in your browser
```
**Expected:** The dashboard loads at http://localhost:8082. A table of vehicles appears, showing TN01TEST01 with its correct type (CAR) and its owner as "User #" and the user ID.

---

**Step 2.2 — Verify Vehicle Sync**
```
1. In the simulator dashboard, check the vehicles table
2. Confirm that the vehicle registered in Scenario 1 appears here
3. Check that the columns show the correct:
   - Vehicle Number: TN01TEST01
   - Vehicle Type: CAR
   - Owner: User # and the ID of Test User
```
**Expected:** All three fields match exactly what is in the main database. The simulator asks for changes every minute.

---

**Step 2.3 — Track a Vehicle**
```
1. In the simulator dashboard, find TN01TEST01
2. Click "Start" if it is parked, then "Track"
3. Watch the coordinates update live in the dashboard table
```
**Expected:** The `current_latitude`, `current_longitude`, and `current_speed_kmh` columns update every few seconds. The `iotStatus` changes from `PARKED` to `RUNNING`.

---

**Step 2.4 — Verify GPS Data in Main Backend**
```
1. Open MySQL Workbench or run a query:
   SELECT * FROM location_tracking ORDER BY id DESC LIMIT 10;
```
**Expected:** New rows are appearing in the `location_tracking` table with the vehicle's coordinates and timestamps. Rows arrive in near real-time.

### ✅ Pass Criteria

| Check | Expected |
|-------|---------|
| Simulator shows approved vehicles | ✅ With correct Number, Type, Owner |
| GPS rows appearing in MySQL | ✅ In `location_tracking` table |
| Simulator status updates live | ✅ PARKED → RUNNING |

---

## 🧪 Scenario 3: The Tolling & Billing Flow

**What This Tests:** Toll adding up while driving, highway detection, distance accumulation, monthly billing.

### Pre-Conditions
- Scenario 2 is running (GPS simulation active)
- At least one highway is registered; simulated vehicles drive on the registered highways
- The user's wallet has a balance

### Steps

**Step 3.1 — Watch the Toll Add Up**
```
1. Log in as the test user and open the Dashboard
2. Note this month's toll
3. Wait 30-60 seconds while the simulation is running
4. Refresh the page
```
**Expected:** This month's toll goes up by distance × rate per km for the vehicle type. The wallet balance stays the same until the monthly bill is paid.

---

**Step 3.2 — Verify Distance Accumulation**
```
1. Call the API in your browser or Postman:
   GET http://localhost:8080/api/highway-usage/total/1
   (replace 1 with the actual vehicle ID)
```
**Expected:** Returns a JSON with `totalDistanceKm` that increases over time while the simulation runs.

---

**Step 3.3 — Verify Highway Usage Sessions**
```
SQL query:
SELECT * FROM highway_usage WHERE vehicle_id = 1 ORDER BY entry_time DESC;
```
**Expected:** One or more session rows. Sessions with `exit_time = NULL` are still open (vehicle still on highway). Closed sessions have both entry and exit times filled.

---

**Step 3.4 — Trigger Monthly Bill Generation**

> Bills cover the previous month and are created on the 1st at 00:30. For testing, create last month's trips first.

```
1. Log in as admin
2. POST http://localhost:8080/api/admin/populate-usage   (sample trips for last month)
3. Admin → Billing → Generate All (Consolidated)
4. Click it again, then Generate All (Individual Vehicles): both must say "No new bills"
```
**Expected:** After bill generation, a record appears in the `bills` table for the test user and vehicle, with the correct month, total distance, and total amount.

### ✅ Pass Criteria

| Check | Expected |
|-------|---------|
| This month's toll increasing | ✅ While on the highway |
| `highway_usage` session records | ✅ Entry/exit tracked correctly |
| `total_distance_km` accumulating | ✅ Via API and in DB |
| Monthly bill generated | ✅ In `bills` table with correct amounts |

---

## 🧪 Scenario 4: The GPS Alert Flow

**What This Tests:** Ending the trip of a vehicle that goes silent, and the admin alert page.

1. Run Scenario 2 until a vehicle has a trip on a highway (Admin → Reports shows its pings on a highway, and the owner's toll for this month goes up).
2. In the simulator dashboard press **Track** on that vehicle, then **Lose signal**. (Not **Stop**: that parks the vehicle and ends the trip normally.)
3. Wait 35 minutes. For a faster test, change `MAX_SILENCE` in `HighwayStateProcessor.java` to 2 minutes, restart the backend and change it back afterwards. The check itself runs every 5 minutes.
4. Log in as admin and open **Alerts**.

| Check | Expected |
|-------|---------|
| Alert | "GPS signal lost" for the vehicle, with the time and place it was last seen |
| Trip | Ended at the time of the last ping, not at the time of the check |
| Wait longer | Still one alert for that vehicle |
| Press **Close** | The alert leaves the list |

For alerts without waiting: **Impossible jump**, or press **Start** on a deactivated vehicle.

---

## 🧪 Scenario 5: Smart Request Workflow (SELL)

**What This Tests:** Vehicle lifecycle request queue, admin approval with notes, notification delivery with admin message.

### Pre-Conditions
- Two users exist (User A and User B)
- User A owns an approved vehicle

### Steps

**Step 5.1 — Submit a SELL Request**
```
1. Log in as User A and open Vehicles
2. Press "Change" on the vehicle, then "Sell"
3. Enter the email of User B and press "Send request"
```
**Expected:** The vehicle shows "Sale requested, waiting for approval". Vehicle ownership has NOT changed yet. An email without an account is refused.

---

**Step 5.2 — Admin Reviews and Rejects (Test Rejection Path)**
```
1. Go to Admin Dashboard → Pending Vehicle Requests
2. Find the SELL request
3. Click "Reject"
4. Enter admin notes: "Insufficient documentation. Please provide transfer agreement."
5. Confirm rejection
```
**Expected:** Request status → `REJECTED`. Vehicle ownership unchanged.

---

**Step 5.3 — Verify Rejection Notification**
```
1. Log in as User A (or view User A's notifications)
2. Check the notification bell
```
**Expected:** Notification reads: "An admin declined your request to sell <number>. Reason: Insufficient documentation. Please provide transfer agreement."

---

**Step 5.4 — Resubmit and Approve**
```
1. Resubmit the SELL request
2. In Admin Dashboard, approve it with notes: "Transfer approved after document review."
3. Verify ownership transfer: vehicle now shows User B as owner
4. Verify User A receives approval notification with admin notes, and User B one about the new vehicle
```

### ✅ Pass Criteria

| Check | Expected |
|-------|---------|
| Ownership unchanged before approval | ✅ |
| Rejection notification with exact notes | ✅ |
| Approval changes ownership in DB | ✅ |
| Approval notification delivered | ✅ With admin notes |

---

## 🧪 Scenario 6: Profile Update Request

**What This Tests:** Profile change governance, admin approval, profile data update.

### Steps

**Step 6.1 — Attempt Direct Edit (Should Be Blocked)**
```
1. Log in as the user and open Profile in the account menu
2. Try to directly edit your name or email
```
**Expected:** Direct editing is blocked by the UI. No direct edit form is available for sensitive fields. "Change details" only sends a request to an admin.

---

**Step 6.2 — Submit a Profile Update Request**
```
1. Press "Change details"
2. Change these, and leave the phone number as it is:
   - Name: Albert Joseph
   - Email: albert.joseph@example.com
3. Press "Send request"
```
**Expected:** The page shows "Waiting for approval" with the new name and email. The user's name and email are still the old values.

---

**Step 6.3 — Admin Approves**
```
1. Admin Dashboard → Profile Requests section
2. Locate the pending request
3. Approve with notes: "Identity verified. Update approved."
```
**Expected:** User's name and email are now updated in the `users` table. The user logs in with the new email from now on.

---

**Step 6.4 — Verify Notification**
```
Check the user's notification bell.
```
**Expected:** Notification: "Your name is now Albert Joseph. Log in with albert.joseph@example.com from now on. Admin note: Identity verified. Update approved."

### ✅ Pass Criteria

| Check | Expected |
|-------|---------|
| Direct edit blocked | ✅ No direct edit option |
| Profile unchanged before approval | ✅ |
| Profile updated after approval | ✅ Name and email changed in DB |
| Notification includes admin notes | ✅ |

---

## 🔬 Database Verification Queries

Use these SQL queries in MySQL Workbench or the MySQL CLI to verify data at any point during testing:

```sql
-- Check all users:
SELECT user_id, name, email FROM users;

-- Check all vehicles and their owners:
SELECT v.vehicle_id, v.vehicle_number, v.vehicle_type, u.name AS owner
FROM vehicles v JOIN users u ON v.user_id = u.user_id;

-- Check wallet balances:
SELECT u.name, w.balance FROM wallets w JOIN users u ON w.user_id = u.user_id;

-- Check last 10 GPS pings:
SELECT * FROM location_tracking ORDER BY id DESC LIMIT 10;

-- Check open highway sessions (vehicle still on highway):
SELECT * FROM highway_usage WHERE exit_time IS NULL;

-- Check all pending requests:
SELECT * FROM vehicle_requests WHERE status = 'PENDING';

-- Check unread notifications for user ID 1:
SELECT * FROM user_notifications WHERE user_id = 1 AND is_read = false;

-- Check recent anomalies:
SELECT * FROM data_anomalies ORDER BY detected_at DESC LIMIT 5;
```

---

## ⚡ Quick API Test (Without Frontend)

If you want to test purely via API calls (Postman, curl, or browser):

```bash
# 0. Log in as admin. The cookies are kept in cookies.txt; delete it afterwards.
curl -s -c cookies.txt http://localhost:8080/api/auth/me
TOKEN=$(grep XSRF-TOKEN cookies.txt | awk '{print $NF}')
curl -b cookies.txt -c cookies.txt -H "X-XSRF-TOKEN: $TOKEN" \
  -H "Content-Type: application/json" http://localhost:8080/api/auth/login \
  -d '{"email":"admin@highway.com","password":"YOUR_ADMIN_PASSWORD"}'

# 1. Create a user:
curl -b cookies.txt -H "X-XSRF-TOKEN: $TOKEN" -X POST http://localhost:8080/api/users \
  -H "Content-Type: application/json" \
  -d '{"name":"Test User","email":"test@example.com","phoneNumber":"9876543210"}'

# 2. Create a highway:
curl -b cookies.txt -H "X-XSRF-TOKEN: $TOKEN" -X POST http://localhost:8080/api/highways \
  -H "Content-Type: application/json" \
  -d '{"highwayName":"NH-44","startLatitude":12.97,"startLongitude":77.59,"endLatitude":13.07,"endLongitude":77.69,"ratePerKmForCar":2.5,"ratePerKmForBike":1.5,"ratePerKmForBus":5.0,"ratePerKmForTruck":5.0}'

# 3. Seed wallets:
curl -b cookies.txt -H "X-XSRF-TOKEN: $TOKEN" -X POST http://localhost:8080/api/admin/seed-wallets

# 4. Send GPS ping (IOT_API_KEY from .env):
curl -X POST http://localhost:8080/api/iot/data \
  -H "X-Device-Key: YOUR_KEY" \
  -H "Content-Type: application/json" \
  -d '{"vehicleId":1,"latitude":12.980,"longitude":77.600,"timestamp":"2026-05-01T14:30:00"}'
```

---

*Testing Guide — Smart Highway Tolling System*
*Maintained by Albert J — [albertcyse@gmail.com](mailto:albertcyse@gmail.com)*
