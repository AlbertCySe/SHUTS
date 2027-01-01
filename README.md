# SHUTS: Smart Highway Usage-Based Tolling System

Pay for the kilometres you drive, not a flat price at a toll booth. Vehicles send their GPS position, SHUTS works out which highway they are on and how far they drive, and once a month the toll is paid from a digital wallet.

MCA final-year project by Albert J, SRM Institute of Science and Technology, Trichy.

## See it live

### **[shuts.onrender.com](https://shuts.onrender.com)**

Nothing to install. Press **Log in as demo user** to see what a driver sees: the wallet, trips, bills and vehicles. Then log out, choose **Admin** and press **Log in as demo admin** for the other side: requests, users, vehicles on the map, highways and billing.

The live site shows the website with sample data, so nothing you press is saved. To see vehicles drive and bills being paid, [run the whole system](#run-it) on your computer.

[![Home page of a user: wallet balance, the bill to pay, and the latest trips on the road](docs/images/home.png)](https://shuts.onrender.com)

## What it looks like

| | |
|---|---|
| ![All trips of a month with the part of the road that was driven](docs/images/trips.png) | ![One vehicle on the map of its highway, with its trips](docs/images/vehicle.png) |
| **Trips:** every trip on its highway, with distance, price per kilometre and toll | **One vehicle:** where it is now, its trips and its alerts |
| ![Requests that wait for the admin](docs/images/requests.png) | ![Bills of a month with the wallet balance of each person](docs/images/billing.png) |
| **Requests:** everything an admin has to decide, in one list | **Billing:** the bills of a month, and whether the wallet covers them |

## Run it

You need **Java 17 or newer (JDK)** and **Node.js 18 or newer**. No database: the demo brings its own.

| | Windows | macOS | Ubuntu / Debian |
|---|---|---|---|
| Install both | `winget install EclipseAdoptium.Temurin.17.JDK`<br>`winget install OpenJS.NodeJS.LTS` | `brew install --cask temurin@17`<br>`brew install node` | `sudo apt install openjdk-17-jdk`<br>Node.js from [nodejs.org](https://nodejs.org/) |

Then open a **new** terminal:

```bash
git clone https://github.com/AlbertCySe/SHUTS.git
cd SHUTS
```

| System | Start | Stop |
|---|---|---|
| Windows | Double-click `start-project.bat` and type `1` for the demo | Close the coloured windows |
| macOS, Linux | `sh start-project.sh` | Ctrl+C |

The first start takes a few minutes, because it downloads the libraries. Then open **http://localhost:3000**

## Log in

| | Email | Password |
|---|---|---|
| User | `user@shuts.demo` | `user1234` |
| Admin | `admin@shuts.demo` | `admin1234` |

The login page also shows these, with a button that logs you in. They exist only in the demo, which answers only on your own computer.

## What to try

1. **As the user:** see the balance, the open bill and the trips. Pay the bill under Bills.
2. **See a vehicle drive:** the simulator at http://localhost:8082 moves the sample vehicles on real roads. After 200 m on a highway, a trip appears on the user's home page and grows.
3. **As the admin:** decide what waits on the first page: a wallet recharge, a vehicle, a profile change, an alert and a failed payment.
4. **Create bills:** Billing → Create bills. Two users still have trips from last month without a bill.
5. **Cause an alert:** in the simulator, let a vehicle jump or lose its signal, then look at the first page of the admin.

To start over with fresh data, stop SHUTS and delete the folder `demo-data`.

## Use your own MySQL database

Start `start-project.bat` and type `2`. It asks for your MySQL login, creates the database and shows the login of your admin. macOS, Linux, sample data for MySQL, and all settings: **[Setup guide](docs/SETUP_GUIDE.md)**.

## How it is built

```
 iot-simulator (8082)  ──GPS every 2 s──►  backend (8080)  ◄──REST──  frontend (3000)
 drives vehicles on                        finds the highway,         pages for users
 the real roads                            measures, bills, pays      and admins
                                                 │
                                           MySQL, or a file in the demo
```

| Folder | What is in it |
|---|---|
| `src/` | Backend: Java 17, Spring Boot, Spring Security, JPA |
| `frontend/` | Website: React, Vite |
| `iot-simulator/` | Stands in for the GPS devices: Spring Boot with its own small database |
| `database/` | Sample data for MySQL |
| `docs/` | Guides and reference |

## Test it

```bash
./mvnw test                          # backend (Windows: .\mvnw.cmd test)
cd iot-simulator && ../mvnw test     # simulator
```

The tests need no MySQL.

## Security

- Passwords are stored as BCrypt hashes. Logins use a server session in a cookie that scripts cannot read, and changes need a CSRF token.
- Every API path is closed unless it is opened on purpose, and users reach only their own data. Tests try every endpoint as a guest and as the wrong user.
- GPS data is accepted only with a device key.
- Backend and simulator answer only on your own computer, unless you change that.
- The demo logins cannot reach a real database: demo mode refuses to start with MySQL or on a public address.

Before putting it on the internet, read [SECURITY.md](SECURITY.md).

## More

| | |
|---|---|
| [Setup guide](docs/SETUP_GUIDE.md) | MySQL, settings, starting each part by hand |
| [Troubleshooting](docs/TROUBLESHOOTING.md) | Something does not work |
| [Project overview](docs/PROJECT_OVERVIEW.md) | The problem, how SHUTS solves it, viva notes |
| [Features](docs/FEATURES.md) | How each feature works |
| [Project structure](docs/PROJECT_STRUCTURE.md) | Every file and folder |
| [API](docs/API_REFERENCE.md) · [Database](docs/DATABASE_SCHEMA.md) · [Test scenarios](docs/TESTING_GUIDE.md) | Reference |

Road data © OpenStreetMap contributors (ODbL). License: [MIT](LICENSE).
