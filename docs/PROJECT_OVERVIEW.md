# Project overview

Why SHUTS exists, how it solves the problem, and notes for the viva. To run it, see the [README](../README.md).

## 📌 The idea

The **Smart Highway Usage-Based Tolling System** is an innovative full-stack web application that completely reimagines how highway toll collection works. Instead of charging a flat fee at a physical toll booth, this system tracks the exact distance each vehicle travels on a highway using GPS coordinates and charges only for what was actually used — fairly, automatically, and transparently.

> **Think of it like an electricity meter for the highway.** You pay for exactly what you consume, not a flat rate regardless of how short or long your trip was.

The entire system — from vehicle registration to monthly billing — is managed digitally, with no physical toll booths, no cash transactions, and no queues. It is built on a modern full-stack architecture using Java (Spring Boot) on the backend, React on the frontend, MySQL as the primary database, and a decoupled IoT Simulation Engine that behaves like real GPS tracking hardware.


---

## 🎯 Problem Statement

### Issues with Traditional Toll Systems

| Problem | Real-World Impact |
|--------|-------------------|
| ❌ **Fixed Flat Charges** | Everyone pays the same rate, regardless of whether they drove 2 km or 200 km |
| ❌ **Long Queues at Booths** | Physical toll booths create traffic bottlenecks, congestion, and wasted fuel |
| ❌ **Cash-Only Transactions** | Leads to corruption, delays, loss of records, and lack of audit trail |
| ❌ **No Billing Transparency** | Users receive no clear breakdown of what they are paying or why |
| ❌ **Unfair Pricing Model** | Short-distance travelers effectively subsidize long-distance travelers |
| ❌ **Environmental Pollution** | Vehicles idling at toll booths produce unnecessary emissions at scale |
| ❌ **No Fraud Detection** | No mechanism to detect abnormal vehicle behavior or ghost registrations |
| ❌ **No Vehicle Lifecycle Oversight** | No formal system for handling sold, scrapped, or deactivated vehicles |

### Our Smart Solution

| Solution | What It Does |
|---------|--------------|
| ✅ **GPS-Based Distance Tracking** | Charges users only for the exact distance they travel on the highway |
| ✅ **Automated Cashless Billing** | No toll booths, no cash — monthly bills are paid from a digital wallet |
| ✅ **Digital Wallet Integration** | Each user has a wallet; bills are deducted from it automatically |
| ✅ **Monthly Consolidated Billing** | Full monthly records with a complete audit trail |
| ✅ **IoT Simulation** | GPS data fed continuously from a simulation engine behaving like real hardware |
| ✅ **Admin Dashboard & Controls** | Administrators monitor, approve, and manage everything from one place |
| ✅ **Automated Fraud Detection** | Impossible jumps, lost signals and inactive vehicles raise alerts for the admin |
| ✅ **Fair Distance-Based Pricing** | Vehicle type × distance × rate per km = exactly what you owe |
| ✅ **Secure Admin Verification** | All critical vehicle and profile changes require explicit Admin approval |
| ✅ **Smart Request & Approval Workflow** | Structured approval queue for all vehicle lifecycle and profile changes |
| ✅ **Live Notification Bell** | Real-time alerts via top-nav bell — polls every 30 seconds |
| ✅ **Optimized Data Retrieval** | Paging and filtering for thousands of vehicle records without lag |
| ✅ **Decoupled Simulator with H2 DB** | Standalone IoT Simulator syncs vehicle metadata from core DB on boot |
| ✅ **Dynamic Route Visualization** | Custom SVG/CSS3 GPS grid mapping — no external map library needed |

---

## 🧠 How The System Works

```
┌─────────────────────────────────────────────────────────────────┐
│  STEP 1: Smart Registration Request + Vehicle Sync              │
│  User requests → Admin Approves → Vehicle Added                │
│  IoT Simulator auto-syncs vehicle metadata on boot             │
└─────────────────────────────────────────────────────────────────┘
                              ↓
┌─────────────────────────────────────────────────────────────────┐
│  STEP 2: GPS Data Collection (Decoupled IoT Simulation)         │
│  Standalone Simulator (Port 8082, H2 DB)                       │
│  Broadcasts live GPS payloads to main backend                  │
└─────────────────────────────────────────────────────────────────┘
                              ↓
┌─────────────────────────────────────────────────────────────────┐
│  STEP 3: Highway Detection                                      │
│  Within 50 m of the real road → on the highway                  │
└─────────────────────────────────────────────────────────────────┘
                              ↓
┌─────────────────────────────────────────────────────────────────┐
│  STEP 4: Precision Distance Calculation                         │
│  Haversine Formula — geodetic distance accounting for          │
│  Earth's curvature (more accurate than Euclidean)              │
└─────────────────────────────────────────────────────────────────┘
                              ↓
┌─────────────────────────────────────────────────────────────────┐
│  STEP 5: Dynamic Toll Calculation                               │
│  Vehicle Type × Distance × Rate/km → Total Toll Amount          │
└─────────────────────────────────────────────────────────────────┘
                              ↓
┌─────────────────────────────────────────────────────────────────┐
│  STEP 6: Consolidated Billing                                   │
│  1st of the month: trips not billed yet → one bill per user     │
└─────────────────────────────────────────────────────────────────┘
                              ↓
┌─────────────────────────────────────────────────────────────────┐
│  STEP 7: Automated Wallet Deduction                             │
│  A day later: bill paid → balance updated → movement recorded   │
└─────────────────────────────────────────────────────────────────┘
```

### Plain English: Step-by-Step

**Step 1 — Smart Registration + Vehicle Sync:**
A user submits a vehicle registration request. It enters the Admin approval queue — it does not take effect immediately. Once the Admin approves it, the vehicle is registered. The digital wallet already exists since the user signed up. When the Standalone IoT Simulator next boots, it queries the main backend and syncs all registered vehicles (Number, Type, Owner Name) into its own embedded H2 database automatically.

**Step 2 — Decoupled GPS Data Collection:**
The Standalone Simulator runs as a completely separate Spring Boot application on Port 8082, with its own H2 database. It manages vehicle movement states and broadcasts live GPS coordinate payloads to the main backend — behaving exactly like real physical GPS tracking hardware would in a production environment.

**Step 3 — Highway Detection:**
Every GPS ping is compared with the real road of each registered highway. Within 50 m the vehicle is on it and a trip begins; when it leaves the road, the trip ends. Road data © OpenStreetMap contributors (ODbL).

**Step 4 — Haversine Distance Calculation:**
For consecutive GPS points while on a highway, the Haversine Formula computes the geodetic distance — the actual shortest path on the surface of the Earth. This accounts for Earth's curvature, making it far more accurate than flat Euclidean distance, especially over longer distances.

> 💡 **Viva Tip:** *"The Haversine Formula treats the Earth as a sphere and computes the great-circle distance between two GPS coordinates. This gives us geodetically accurate distance — significantly better than Euclidean approximations for real-world applications."*

**Step 5 — Toll Calculation:**
Toll = Distance × Rate per km for the vehicle's type. Rates are stored per highway — so different highways charge different rates. CAR, BIKE, BUS, and TRUCK each have separate rates. The calculation happens automatically inside the GPS pipeline.

**Step 6 — Monthly Billing:**
On the 1st of each month, a Spring Scheduler automatically aggregates all highway usage records per user into a consolidated monthly bill, stores it in the `bills` table, and makes it visible on the user's billing dashboard.

**Step 7 — Wallet Deduction:**
Tolls are not taken while driving. A day after the monthly bill is created, it is deducted from the owner's wallet. The bill, the balance and a permanent wallet record change in one database transaction.

---

## 🛠️ Technology Stack

### Backend

| Component | Technology | Version | Purpose |
|-----------|-----------|---------|---------|
| **Language** | Java | 17 LTS | Core backend language — stable, enterprise-grade |
| **Framework** | Spring Boot | 3.2.1 | REST API, scheduling, validation, auto-configuration |
| **ORM** | Spring Data JPA | 3.2.1 | Maps Java objects to database tables — no raw SQL |
| **Main Database** | MySQL | 8.0+ | Persistent storage for all platform data |
| **Simulator Database** | H2 | 2.2.224 | Embedded fast-storage inside the Standalone IoT Simulator |
| **Build Tool** | Maven | 3.6+ | Dependency management and packaging |
| **Validation** | Spring Validation | 3.2.1 | Validates GPS coordinates and inputs before processing |
| **Scheduling** | Spring Scheduler | 3.2.1 | Runs automated background tasks (monthly billing) |

### Frontend

| Component | Technology | Version | Purpose |
|-----------|-----------|---------|---------|
| **Library** | React | 18.2 | Builds all interactive web dashboards |
| **Build Tool** | Vite | 5.0 | Fast build and instant hot module reload |
| **Routing** | React Router | 6.x | Navigates between pages without full browser reload |
| **HTTP Client** | Axios | 1.6 | Communicates with the Spring Boot backend REST API |
| **Visualization** | Custom SVG/CSS3 | — | GPS route map — no external map services required |
| **Styling** | Vanilla CSS3 (Modular) | — | Per-component stylesheets |

### Additional Modules

| Module | Technology | Purpose |
|--------|-----------|---------|
| **Standalone IoT Simulator** | Spring Boot + H2 | Fully decoupled GPS simulator on Port 8082 |
| **Fraud Detection Engine** | Custom Java algorithms | Detects lost signals, impossible jumps, long stops and inactive vehicles |
| **Notification Engine** | Spring Boot + HTTP Polling | 30-second polling delivers alerts to frontend |
| **Request Workflow Engine** | Spring Boot | Admin approval queue — 5 vehicle lifecycle operations |
| **Highway State Processor** | Spring Boot Service | Manages vehicle session entry/exit for accurate billing |

---

## ✨ Key Technical Highlights — Viva Reference

| Feature | Implementation | What to Say at Viva |
|---------|---------------|---------------------|
| **Distance Calculation** | Haversine Formula | "Geodetically accurate — accounts for Earth's curvature" |
| **Highway Detection** | Distance to the real road | "Only vehicles within 50 m of the road are charged, not everyone in a box around it" |
| **Toll Calculation** | Rate × Haversine distance | "Fully automated inside the GPS pipeline — zero manual steps" |
| **Fraud Detection** | Rule-based anomaly engine | "One open alert per vehicle and problem, reviewed by an admin" |
| **Admin Approval** | Request queue + state machine | "Prevents unauthorized data changes at the architecture level" |
| **Billing** | Spring Scheduler + BillService | "Fully automated monthly audit trail" |
| **Notifications** | HTTP polling every 30s | "Pragmatic real-time — simpler and reliable vs WebSockets at this scale" |
| **Route Visualization** | Custom SVG/CSS3 | "Built from scratch — no paid APIs, demonstrates custom rendering" |
| **Standalone Simulator** | Spring Boot + H2 | "Mirrors real hardware decoupling — syncs metadata, acts like GPS devices" |
| **Data Governance** | All changes via request queue | "No user can tamper with data unilaterally" |

---

## 🗺️ Roadmap

### ✅ Completed
- [x] Full backend REST API (controllers, services, repositories)
- [x] MySQL schema — 11 tables, fully normalized
- [x] GPS ingestion and processing pipeline
- [x] Highway detection on the real road
- [x] Haversine formula distance calculation
- [x] Automated toll calculation (embedded in pipeline)
- [x] Rule-based fraud and anomaly detection
- [x] Standalone IoT Simulator with its own H2 DB
- [x] Complete frontend (Admin + User dashboards)
- [x] Highway usage session tracking
- [x] Smart Request System — 5 lifecycle operations
- [x] Real-time notification polling + notification bell UI
- [x] Dynamic route visualization (custom SVG/CSS3)
- [x] Modular CSS3 architecture
- [x] Paging and filtering for large datasets
- [x] Admin approval workflow with notes + notification delivery
- [x] Logins with roles, sessions and CSRF protection
- [x] Bills and password links by email
- [x] Demo mode with sample data and logins
- [x] Strict data governance — all changes require admin approval

### 🚧 In Progress
- [ ] New design for the remaining user pages and the admin pages
- [ ] PDF export for monthly bills
- [ ] Code cleanup for academic submission

### 📋 Future Enhancements
- [ ] WebSocket real-time notifications
- [ ] Mobile application (React Native or PWA)
- [ ] Advanced analytics and charting
- [ ] Google Maps / OpenStreetMap integration

---

## 🙏 Acknowledgments

- **SRM Institute of Science and Technology — Trichy** — excellent academic environment and resources
- **MCA Department Faculty** — guidance and mentorship throughout the project
- **Spring Framework Team** — robust, enterprise-grade Spring Boot framework
- **React Team** — powerful and flexible UI library
- **MySQL & H2 Communities** — reliable open-source database engines
- **Stack Overflow Community** — countless community solutions and best practices
- **Family & Friends** — continuous support and encouragement
