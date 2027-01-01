# 🐛 Troubleshooting Guide
### Smart Highway Usage-Based Tolling System

> **Back to:** [README.md](../README.md) | **Related:** [Setup Guide](SETUP_GUIDE.md)

---

## 📌 How to Use This Guide

Find your symptom in the Quick Reference table, then jump to the detailed section.

### Quick Reference

| Symptom / Error | Section |
|----------------|---------|
| The login is unknown | [Logins](#which-login-do-i-use) |
| `mvn: command not found` | [#1](#issue-1-maven-not-found) |
| `npm` / `node` not found | [#2](#issue-2-nodejs-not-found) |
| MySQL connection refused / Access denied | [#3](#issue-3-mysql-connection-failed) |
| Port 8080 already in use | [#4](#issue-4-port-8080-already-in-use) |
| Port 3000 already in use | [#5](#issue-5-port-3000-already-in-use) |
| `npm install` fails | [#6](#issue-6-npm-install-fails) |
| CORS error in browser console | [#7](#issue-7-cors-errors) |
| Map / route visualization blank | [#8](#issue-8-map-visualization-not-rendering) |
| Notification bell not updating | [#9](#issue-9-notification-bell-not-working) |
| Vehicle request stuck in PENDING | [#10](#issue-10-request-stuck-in-pending) |
| Simulator shows no vehicles | [#11](#issue-11-simulator-shows-no-vehicles) |
| No GPS data in `location_tracking` | [#12](#issue-12-no-gps-data-being-stored) |
| Wallet balance not changing | [#13](#issue-13-wallet-not-deducting) |
| Backend crashes on startup | [#14](#issue-14-backend-crashes-on-startup) |
| `tolling_system` database not created | [#15](#issue-15-database-not-created) |
| Frontend shows blank white page | [#16](#issue-16-frontend-blank-page) |
| Direct page links return 404 on deployment | [#17](#issue-17-spa-routing-404s-on-deployment) |
| Anomaly detection never fires | [#18](#issue-18-anomaly-detection-not-firing) |
| Monthly bills generated twice | [#19](#issue-19-duplicate-bills-generated) |
| Deleted vehicle still in the simulator | [#20](#issue-20-deleted-vehicle-still-in-the-simulator) |

---

## Which Login Do I Use?

- **Demo:** `user@shuts.demo` / `user1234` and `admin@shuts.demo` / `admin1234`. The login page shows them too. If they are refused, someone changed them: stop SHUTS and delete the folder `demo-data`.
- **MySQL:** the admin login is in `.env` (`ADMIN_EMAIL`, `ADMIN_PASSWORD`). To change a forgotten password, write a new one there and start again. Users create their own account.

The login page shows no demo logins? Then SHUTS runs with MySQL. Use `start-project.bat /demo` or `sh start-project.sh --demo`.

---

## Issue 1: Maven Not Found

Maven does not have to be installed. Use the wrapper in the main folder, which downloads it: `.\mvnw.cmd` on Windows, `./mvnw` on macOS and Linux. The first time needs the internet.

---

## Issue 2: Node.js Not Found

Install it with `winget install OpenJS.NodeJS.LTS` on Windows, or from https://nodejs.org/. Then open a **new** terminal window, because open ones do not see it. `node -v` must show 18 or higher.

---

## Issue 3: MySQL Connection Failed

**Symptoms:**
```
com.mysql.cj.jdbc.exceptions.CommunicationsException: Communications link failure
java.sql.SQLException: Access denied for user 'root'@'localhost'
Connection refused to host: localhost, port: 3306
```

**Fix A — MySQL service not running:**
```bash
# Windows: start-project.bat starts it. By hand: Win+R → services.msc → MySQL80 → Start
# macOS:   brew services start mysql
# Linux:   sudo systemctl start mysql
```

**Fix B — Wrong credentials in `.env`:** `start-project.bat` asks for the right login and saves it. By hand:
```bash
# Open your .env file and verify:
DB_USERNAME=root
DB_PASSWORD=your_actual_password

# Common mistakes:
# Quotes around value:  DB_PASSWORD="pass"   ← WRONG
# Spaces around =:      DB_PASSWORD = pass   ← WRONG
# Wrong password — verify manually:
mysql -u root -p    # try your password here
```

**Fix C — MySQL port is not 3306:**
```properties
# In application.properties, change the URL:
spring.datasource.url=jdbc:mysql://localhost:YOUR_PORT/tolling_system?createDatabaseIfNotExist=true
```

---

## Issue 4: Port 8080 Already in Use

**Symptom:**
```
Web server failed to start. Port 8080 was already in use.
```

**Fix A — Kill the process:**
```bash
# Windows:
netstat -ano | findstr :8080
taskkill /PID <pid> /F

# macOS / Linux:
lsof -ti:8080 | xargs kill -9
```

**Fix B — Change the backend port:**
```properties
# application.properties:
server.port=8081
```
Then update `frontend/vite.config.js`:
```javascript
proxy: { '/api': { target: 'http://localhost:8081', changeOrigin: true } }
```

---

## Issue 5: Port 3000 Already in Use

```bash
# Windows:
netstat -ano | findstr :3000
taskkill /PID <pid> /F

# OR change in vite.config.js:
server: { port: 3001 }
```

---

## Issue 6: npm Install Fails

**Fix A — Clear cache and reinstall:**
```bash
cd frontend
npm cache clean --force
rd /s /q node_modules     # Windows
rm -rf node_modules       # macOS/Linux
del package-lock.json     # Windows
rm package-lock.json      # macOS/Linux
npm install
```

**Fix B — Corporate/college proxy:**
```bash
npm config set proxy http://your-proxy-server:port
npm config set https-proxy http://your-proxy-server:port
npm install
```

**Fix C — Node.js version too old:**
```bash
node -v   # Must be 18.x.x or higher
# If lower: winget install OpenJS.NodeJS.LTS, or download from nodejs.org
```

---

## Issue 7: CORS Errors

The website passes `/api` on to the backend, so the browser should never call port 8080 itself.

- **The pages say the server does not answer:** the backend is not running. http://localhost:8080/api/users must answer `Please log in.`
- **"blocked by CORS policy" or a 403 on every change:** the website is not open at `http://localhost:3000`. The backend accepts changes only from there (`CorsConfig.java`).

---

## Issue 8: Map Visualization Not Rendering

**Symptom:** GPS route map area appears blank.

**Fix A — No GPS data exists yet:**
```sql
SELECT COUNT(*) FROM location_tracking WHERE vehicle_id = 1;
-- If 0: start the IoT simulator first
```

**Fix B — Google Maps iframe blocked:**
The position window on the admin Vehicles page (`AdminVehicleTrackingModal.jsx`) uses an OpenStreetMap iframe. Some networks block iframe embeds.
- Try opening the map in a different browser
- Try disabling browser extensions that block iframes

**Fix C — JavaScript error:**
```
1. F12 → Console tab → look for red errors
2. Common: "vehicleId is undefined" → check the vehicle ID being passed to the modal
```

---

## Issue 9: Notification Bell Not Working

**Symptom:** Bell shows no badge even after admin action.

**Fix A — Wrong API path:**
```
⚠️ CRITICAL: Correct path is /api/notifications
             NOT /api/user-notifications (missing prefix!)

Test:
GET http://localhost:8080/api/notifications/user/1
```

**Fix B — Wrong user ID passed:**
```
1. F12 → Network tab → filter by "notifications"
2. Wait 30 seconds — watch for the polling request
3. Check the URL: /api/notifications/user/{id} — is {id} correct?
```

**Fix C — Polling not running:**
```
1. F12 → Network tab → filter "unread-count"
2. Wait 30+ seconds — a request should fire every 30s
3. If none: check Header.jsx for the setInterval/useEffect
```

**Fix D — Notification not created in DB:**
```sql
SELECT * FROM user_notifications WHERE user_id = 1 ORDER BY created_at DESC LIMIT 5;
-- If empty after admin action: check VehicleRequestService.approve() method
```

---

## Issue 10: Request Stuck in Pending

```
1. Go to Admin Dashboard → Pending Requests section
2. Find the request → Approve or Reject it

If not visible in Admin UI despite being in DB:
SELECT * FROM vehicle_requests WHERE status = 'PENDING';
-- Check browser console for errors loading the admin requests component
```

---

## Issue 11: Simulator Shows No Vehicles

**Look at the red bar in the simulator dashboard.** It says what is missing:

- *"cannot be reached"*: the main backend is not running, or `CORE_API_BASE` is wrong. The simulator connects by itself once it runs.
- *"IOT_API_KEY must be the same"*: start both apps with the same `.env`.
- *"no highways yet"*: add a highway in Admin → Highways.

No red bar but no vehicles: approve at least one vehicle in the main project. It appears within a minute.

---

## Issue 12: No GPS Data Being Stored

**Fix A — Simulator not broadcasting to main backend:**
```
Check simulator's application.properties:
core.api.base=http://localhost:8080

If the simulator says "The main backend refuses the GPS data", IOT_API_KEY is missing or
different. The backend and simulator must both be started with the same value from .env.

Check main backend terminal (blue window) for incoming POST /api/iot/data requests.
```

**Fix B — Vehicle ID mismatch:**
```
The simulator sends coreVehicleId values. If these don't match real
vehicle IDs in MySQL, every ping is rejected with a 404.
Approved vehicles appear in the simulator within a minute.
```

---

## Issue 13: Wallet Not Deducting

Tolls are not taken while driving. They are added up on the user dashboard and leave the wallet when the monthly bill is paid. If the dashboard toll stays at 0:

**Fix A — Vehicle not on the road of a highway:**
```sql
SELECT is_on_highway, COUNT(*) FROM location_tracking
WHERE vehicle_id = 1 GROUP BY is_on_highway;
-- If all is_on_highway = false: the vehicle was never within 50 m of a registered highway.
```
Simulated vehicles always drive on registered highways, except during a detour. Also check Admin → Highways: if a highway shows **Find road**, only a straight line between its ends is charged. Trips under 0.2 km and vehicles that are not `ACTIVE` are free.

**Fix B — No highways registered:**
```sql
SELECT * FROM highways;
-- If empty: add one in Admin → Highways
```

---

## Issue 14: Backend Crashes on Startup

**Symptom:**
```
APPLICATION FAILED TO START
Description: Failed to configure a DataSource
```
→ MySQL is not running or credentials are wrong. See [Issue 3](#issue-3-mysql-connection-failed).

---

## Issue 15: Database Not Created

**Symptom:** `Unknown database 'tolling_system'`

**Fix:**
```sql
mysql -u root -p
CREATE DATABASE IF NOT EXISTS tolling_system;
EXIT;
```
Then restart the backend — tables are created automatically.

> **Why this happens:** The `createDatabaseIfNotExist=true` JDBC parameter normally handles this, but it can fail on some MySQL configurations where the user lacks `CREATE DATABASE` permissions.

---

## Issue 16: Frontend Blank Page

**Fix A — JavaScript error on load:**
```
F12 → Console → look for red errors → fix the import path or missing component
```

**Fix B — Dependencies not installed:**
```bash
cd frontend && npm install && npm run dev
```

---

## Issue 17: SPA Routing 404s on Deployment

**Symptom:** Links such as `/admin` return a 404 when the built website is on a static web server.

**Fix:** Let the web server answer every unknown path with `index.html`, and pass `/api` on to the backend. GitHub Pages cannot do that, and has no backend.

---

## Issue 18: Anomaly Detection Not Firing

**Symptom:** Closed the simulator but no alert appeared in Admin → Alerts.

**Cause:** "Stop" parks the vehicles off the road, which ends their trips without an alert. Close the window or use "Lose signal" instead. An alert comes after 30 minutes of silence, checked every 5 minutes, and only if the vehicle had an open trip on a highway. If an alert of the same type is already open for that vehicle, it counts the new one instead of adding a row.

For a faster test, lower `MAX_SILENCE` in `HighwayStateProcessor.java` and restart the backend. Change it back afterwards.

---

## Issue 19: Duplicate Bills Generated

**Symptom:** A user has two bills for the same month.

This can be correct: one bill can cover all vehicles while another covers a trip added later. A trip is never on two bills.

Older versions did create real duplicates. Those are listed under **Admin → Billing → Duplicate Bills**, are never deducted, and can be cancelled there. Do not delete bills with SQL: their trips would keep pointing at the missing bill and never be charged.

---

## Issue 20: Deleted Vehicle Still in the Simulator

The simulator asks the main backend for changes every minute, so the vehicle disappears by itself. No restart is needed.

---

## 🔬 Advanced Diagnostics

### Check All Services at Once

```bash
curl http://localhost:8080/api/users           # Backend
curl http://localhost:3000                     # Frontend (browser only)
curl http://localhost:8082/api/simulation/status  # Simulator
mysql -u root -p -e "SHOW DATABASES;"         # MySQL
```

### Show Every SQL Statement (Temporary)

Set the variable `LOGGING_LEVEL_ORG_HIBERNATE_SQL=DEBUG` before starting the backend, for example in PowerShell with `$env:LOGGING_LEVEL_ORG_HIBERNATE_SQL = "DEBUG"`.

---

### Useful Diagnostic SQL Queries

```sql
-- Check all users:
SELECT user_id, name, email FROM users;

-- Check vehicles and owners:
SELECT v.vehicle_id, v.vehicle_number, v.vehicle_type, v.status, u.name
FROM vehicles v JOIN users u ON v.user_id = u.user_id;

-- Check wallet balances:
SELECT u.name, w.balance, w.last_updated FROM wallets w JOIN users u ON w.user_id = u.user_id;

-- Last 10 GPS pings:
SELECT * FROM location_tracking ORDER BY id DESC LIMIT 10;

-- Open highway sessions (vehicle still on highway):
SELECT * FROM highway_usage WHERE exit_timestamp IS NULL;

-- All pending requests:
SELECT * FROM vehicle_requests WHERE status = 'PENDING';

-- Unread notifications for user 1:
SELECT * FROM user_notifications WHERE user_id = 1 AND is_read = false;

-- Recent anomalies:
SELECT * FROM data_anomalies ORDER BY detected_at DESC LIMIT 10;

-- Bills this month:
SELECT * FROM bills WHERE bill_month = '2026-05';
```

---

*Troubleshooting Guide — Smart Highway Tolling System*
*Maintained by Albert J — [albertcyse@gmail.com](mailto:albertcyse@gmail.com)*
