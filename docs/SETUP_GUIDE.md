# Setup guide

The quick way is in the [README](../README.md): the demo needs only Java and Node.js. This guide covers MySQL, the settings, and starting each part by hand.

## Demo or MySQL

| | Demo | MySQL |
|---|---|---|
| For | Trying SHUTS, showing it to others | Keeping your own data |
| Needs | Java 17+, Node.js 18+ | The same, and MySQL 8 |
| Data | Sample highways, people, trips and bills | Empty, or the sample data below |
| Logins | Known to everyone, see the README | Your own |
| Stored in | The folder `demo-data` | The MySQL database `tolling_system` |

The two never mix. You can switch at any time.

## MySQL on Windows

1. Install MySQL 8, for example with `winget install Oracle.MySQL` or from [dev.mysql.com](https://dev.mysql.com/downloads/installer/). Remember the password you choose for `root`.
2. Start `start-project.bat` and type `2`.
3. Enter your MySQL login. The script starts MySQL if it is not running and asks again if the login is refused.
4. At the end it shows the login of your admin. It is also saved in the file `.env`.

From then on `start-project.bat` uses MySQL without asking.

| Option | Effect |
|---|---|
| `/demo` | Starts the demo, even if MySQL is set up |
| `/mysql` | Uses MySQL |
| `/sim`, `/nosim` | With or without the vehicle simulator |
| `/quiet` | No questions, no browser, no pause: for scripts |

## MySQL on macOS and Linux

1. Install and start MySQL 8:
   - macOS: `brew install mysql && brew services start mysql`
   - Ubuntu, Debian: `sudo apt install mysql-server`. There, `root` works only with `sudo`, so create a user for SHUTS:
     ```bash
     sudo mysql -e "CREATE USER 'shuts'@'localhost' IDENTIFIED BY 'choose-a-password'; GRANT ALL ON tolling_system.* TO 'shuts'@'localhost';"
     ```
2. Copy the settings with `cp .env.example .env`, then fill in `DB_USERNAME`, `DB_PASSWORD` and an `ADMIN_PASSWORD` of at least 8 characters.
3. Run `sh start-project.sh`. Because there is a `.env` file, it uses MySQL. `--demo` starts the demo instead, and `--nosim` leaves out the simulator.

## Sample data for MySQL

`database/sample-data.sql` holds 25 highways, 19 users, 30 vehicles and their trips and bills. It **replaces** the tables in `tolling_system`, so only import it into a new or unneeded database. Stop SHUTS first.

```bash
mysql -u root -p -e "CREATE DATABASE IF NOT EXISTS tolling_system"
mysql -u root -p tolling_system -e "source database/sample-data.sql"
```

On Windows `mysql` is usually in `C:\Program Files\MySQL\MySQL Server 8.0\bin`. The next start of SHUTS brings the data up to date.

The sample users have no passwords. Log in as your admin, open Users, and use **Password link** to let one of them set a password.

## First steps with an empty database

1. Log in as the admin and add a highway under Highways. SHUTS finds the real road between its two ends.
2. Create an account on the website and ask for a vehicle under Vehicles.
3. As the admin, approve the vehicle. The simulator takes it over within a minute.
4. Ask for a wallet recharge as the user and approve it as the admin. Bills are created on the 1st for the month before.

## Starting each part by hand

Three terminals, from the main folder. On Windows use `.\mvnw.cmd` and `..\mvnw.cmd`.

```bash
# 1. Backend, with the demo
./mvnw spring-boot:run -Dspring-boot.run.profiles=demo
# or with MySQL and the settings in .env
./mvnw spring-boot:run

# 2. Website
cd frontend
npm ci
npm run dev

# 3. Simulator, from its own folder
cd iot-simulator
../mvnw spring-boot:run -Dspring-boot.run.profiles=demo   # leave out the profile for MySQL
```

In PowerShell, put quotes around the profile: `"-Dspring-boot.run.profiles=demo"`. Maven does not have to be installed, `mvnw` downloads it.

## Settings

They belong in `.env`, which is never committed. Environment variables with the same name win over it. Write values without quotes and without spaces around `=`.

| Name | Meaning | Without it |
|---|---|---|
| `DB_USERNAME`, `DB_PASSWORD` | MySQL login | `root`, no password |
| `DB_URL` | Address of another database | MySQL on this computer, port 3306 |
| `ADMIN_EMAIL`, `ADMIN_PASSWORD` | Login of the admin, set again on every start | `admin@highway.com` with a random password, shown once by the backend |
| `IOT_API_KEY` | Key the simulator needs to send GPS data | GPS data is refused. The start scripts create one |
| `EMAIL_ENABLED` | `true` sends bills and password links | No emails |
| `EMAIL_USERNAME`, `EMAIL_PASSWORD`, `EMAIL_FROM` | Gmail address and app password | |
| `ROUTING_URL` | Route server that finds the road of a new highway. Empty turns it off | `https://router.project-osrm.org` |
| `SERVER_ADDRESS` | Who can reach the backend. Read [SECURITY.md](../SECURITY.md) before changing it | Only this computer |
| `COOKIE_SECURE` | `true` when the site runs on HTTPS | `false` |
| `FRONTEND_URL` | Where password links point | `http://localhost:3000` |

On macOS and Linux, double a backslash in a value: `\\`.

**Forgot the admin password?** Write a new one after `ADMIN_PASSWORD=` in `.env` and start again.

**Users from before December 2026** logged in with their phone number. That no longer works: each of them sets a password through **Forgot password?** or a link from the admin.

## Live preview

It is at [shuts.onrender.com](https://shuts.onrender.com).

The website can be shown on the internet without a backend. It then answers every request from recorded sample data, and nothing can be changed. The demo itself must not go online, because its logins are public.

- **On your computer:** in `frontend`, run `npm run build:preview` and then `npm run preview`.
- **On [render.com](https://render.com):** choose New, then Blueprint, and pick this repository. Render reads `render.yaml`. Every push to the chosen branch updates the site.
- **New sample data:** start the demo with the simulator, wait some minutes and run `node scripts/record-preview.mjs` in `frontend`. It only records from a backend in demo mode.

## Is it running?

| Address | Expected |
|---|---|
| http://localhost:3000 | The login page |
| http://localhost:8080/api/users | `Please log in.` |
| http://localhost:8082 | The simulator with a list of vehicles |

If not, see [Troubleshooting](TROUBLESHOOTING.md).
