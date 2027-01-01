# 🛰️ IoT Simulator
### Smart Highway Usage-Based Tolling System

[![Spring Boot](https://img.shields.io/badge/Spring%20Boot-3.2.1-brightgreen.svg)](https://spring.io/projects/spring-boot)
[![H2](https://img.shields.io/badge/H2-2.2.224-darkblue.svg)](https://www.h2database.com/)
[![Java](https://img.shields.io/badge/Java-17-orange.svg)](https://www.oracle.com/java/)
[![Version](https://img.shields.io/badge/Version-1.1.0-blue.svg)]()
[![Port](https://img.shields.io/badge/Port-8082-purple.svg)]()

> A fully standalone Spring Boot application that simulates an array of real physical GPS tracking devices.
> Runs on **Port 8082** with its own embedded H2 database and a built-in HTML/JS telemetry dashboard.

---

## 📌 What This Is

A separate application that behaves like GPS devices in vehicles. It drives every active vehicle of the main backend along the backend's own highways and sends the positions, as real devices would.

- **Vehicles and roads come from the main backend** (`/api/vehicles`, `/api/highways` and `/api/highways/{id}/road`), and are checked again every minute. A new vehicle or highway appears by itself. No internet is needed.
- **Vehicles never teleport.** They drive along the road, continue there after a break or a restart, and begin the next trip where the last one ended: the way back, or another highway that starts there.
- **Nothing is lost when the backend is down.** Positions wait in memory and are sent later in order: one every 10 seconds per vehicle, up to about 4 hours. They are lost if the simulator itself is closed in the meantime.

---

## 🚀 Quick Start

The start scripts in the main folder start the simulator too. By hand:

1. Start the main backend.
2. Run `run-simulator.bat`, or `../mvnw spring-boot:run` in this folder. With the demo on macOS and Linux, add `-Dspring-boot.run.profiles=demo`.
3. Open http://localhost:8082

The order does not matter: without the backend, the simulator waits and tries again every 5 seconds. The dashboard shows what is wrong.

Tests: `../mvnw test`

---

## 🎬 Showing What Can Happen

Press **Track** on a vehicle in the dashboard:

| Button | What happens in the main backend |
|---|---|
| **Stop** | The vehicle parks 300 m off the road, so its trip ends |
| **Lose signal** | Nothing is sent. After 30 minutes the trip ends and an alert "GPS signal lost" is raised. If the signal returns earlier, the gap is charged |
| **Impossible jump** | The vehicle appears up to 30 km away. This is not charged and raises an alert "Impossible jump" |
| **Leave highway** | A detour of 2 km. The trip ends, and a new one begins after the return |
| **Start** on a deactivated or scrapped vehicle | It drives, is not charged, and raises an alert "Inactive vehicle driving" |

Press **Stop All** before closing the simulator. Otherwise open trips look like a lost signal, and raise alerts half an hour later.

---

## ⚙️ Settings

**In the dashboard**, under Settings: speeds, chances of traffic, stops, breaks and detours, and the intervals for moving, sending and saving. They work at once and return to the defaults at the next start.

**In `application.properties`** or as environment variables:

| Setting | Variable | Default |
|---|---|---|
| Main backend | `CORE_API_BASE` | `http://localhost:8080` |
| Shared key | `IOT_API_KEY` | from `../.env` |
| Address to listen on | `SIMULATOR_ADDRESS` | `127.0.0.1` |

The controls have no login, so the simulator only accepts connections from this computer.

---

## 📂 Structure

```
src/main/java/com/highway/iot/
├── model/
│   ├── Route.java                 ← one driving direction of a highway
│   ├── VehicleSimulator.java      ← one vehicle: where it is and how it moves
│   ├── Ping.java                  ← one GPS message
│   └── SimulatorSettings.java     ← settings, which check themselves
├── service/
│   ├── SimulationService.java     ← ⭐ all vehicles: sync, driving, start and stop
│   ├── SimulationSchedule.java    ← what runs how often
│   ├── RouteService.java          ← routes from the backend's highways
│   ├── BackendClient.java         ← calls to the main backend
│   ├── PingSender.java            ← sends pings, keeps them while the backend is down
│   ├── SimulatorPersistenceService.java ← positions for the next start
│   └── SimulatorSettingsService.java
├── controller/                    ← API for the dashboard and the main website
└── entity/, repository/           ← H2 tables simulated_vehicles and vehicle_history
src/main/resources/static/         ← dashboard (HTML, JS, CSS)
data/
├── iot_simulator_db.mv.db         ← H2 database: vehicle details, status, trip events
└── vehicle-state.json             ← highway, direction and kilometre of each vehicle
```

In demo mode these files are in `demo-data/` in the main folder instead.

To look into the database, stop the simulator and open `jdbc:h2:file:./data/iot_simulator_db` with user `sa` and password `password`.

---

## 📡 API (Port 8082)

| Method | Path | Purpose |
|---|---|---|
| GET | `/api/simulation/status` | Counts, running vehicles, waiting pings and the current problem |
| GET | `/api/simulation/vehicles` | All vehicles with their position |
| POST | `/api/simulation/start-all`, `/stop-all` | Start or park all vehicles |
| POST | `/api/simulation/vehicles/{id}/{action}` | `start`, `stop`, `lose-signal`, `restore-signal`, `jump`, `detour` |
| GET, PUT | `/api/iot/settings` | Settings |
| POST | `/api/iot/settings/reset` | Default settings |
| GET | `/api/iot/live-locations` | Live positions for the main website |

---

## 🙏 Part of the Main Project

This simulator is a sub-component of the **Smart Highway Usage-Based Tolling System** — MCA Final Year Project at SRM Institute of Science and Technology, Trichy.

For the full project documentation, see the [main README](../README.md) or the [docs/ folder](../docs/).

---

*IoT Simulator v1.1.0 — Smart Highway Tolling System*
*Maintained by Albert J — [albertcyse@gmail.com](mailto:albertcyse@gmail.com)*
