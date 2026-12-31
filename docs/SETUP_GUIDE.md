# 📋 Complete Setup Guide
### Smart Highway Usage-Based Tolling System

> **Back to:** [README.md](../README.md) | **Related:** [Manual Setup](MANUAL_SETUP.md) · [Troubleshooting](TROUBLESHOOTING.md)

---

## 📌 Before You Begin

| Requirement | Version | Check Command | Get It |
|-------------|---------|--------------|--------|
| Java (JDK) | 17 LTS | `java -version` | https://adoptium.net/ |
| Node.js | 18+ | `node -v` | https://nodejs.org/ |
| npm | 8+ | `npm -v` | Included with Node.js |
| MySQL | 8.0+ | Check Services | https://dev.mysql.com/downloads/mysql/ |
| Maven | 3.6+ | `mvn -v` | **Handled automatically** |
| OS | Windows 10/11 | — | For `.bat` scripts |
| RAM | 4 GB min | — | 8 GB recommended |

> ℹ️ **Maven is handled automatically.** The project includes a Maven wrapper (`mvnw.cmd`) and a `fix-maven.bat` script — no manual Maven installation required.

---

## ⚡ Helper Scripts — What Each One Does

### `start-project.bat` ⭐ — Primary Launcher

What it does, in this order. It stops with one clear message if something is missing.

1. **Settings:** creates `.env` on the first run (asks for the MySQL login), adds the simulator key if it is missing, and passes everything in `.env` to the backend.
2. **Programs:** checks Java 17 or newer and Node.js, starts MySQL if it is not running (Windows may ask for permission), asks for the MySQL login again if the one in `.env` is refused, and checks that ports 8080 and 3000 are free.
3. **Backend:** builds it with the Maven wrapper, or with an installed Maven if the wrapper cannot be downloaded.
4. **Website:** installs its packages if they are missing or outdated.
5. **Start:** opens the backend (blue window) and the website (yellow window), waits until each one answers, asks whether to start the simulator too (purple window), and opens the browser.

| Option | Effect |
|---|---|
| `/sim` | Starts the simulator without asking |
| `/nosim` | Does not start it |
| `/quiet` | No questions, no browser, no pause at the end |

### `iot-simulator\run-simulator.bat`: Vehicle Simulator

Starts only the simulator, waits until it answers and opens http://localhost:8082. It can be started before or after the backend. If it is already running, only the dashboard is opened. Press **Stop All** in the dashboard before closing its window.

---

### `fix-maven.bat` 🛠️ — Maven Installer & Fixer

Clears the local `.m2` cache for problematic artifacts and retries the download. Downloads a portable Maven binary to `C:\maven-portable\` if Maven isn't installed at all. Specifically designed to work around common student network environments with proxy/firewall restrictions.

**When to use:** If `mvn` is not found or `mvnw.cmd` fails with dependency download errors.

---

### `install-nodejs.bat` 🚀 — Node.js Installer

Silently downloads the latest LTS Node.js and configures your system PATH. After running, `node` and `npm` work immediately in new terminal windows.

**When to use:** If `node -v` or `npm -v` return "command not found."

---

### `install-maven-offline.bat` 🔌 — Offline Maven Installer

Installs Maven from a bundled archive without requiring an internet connection.

**When to use:** If you are on a slow or completely offline network and `fix-maven.bat` fails.

---

## 🗝️ Credential Configuration

### Option A — Automatic (Recommended)

Run `start-project.bat`. On first run with no `.env` file:
```
[1/5] Settings
      First start: your MySQL login is saved in the file .env on this computer.

      MySQL username (Enter for root): root
      MySQL password: ___________
```
Credentials are saved and reused on every future launch.

### Option B — Manual

```bash
copy .env.example .env
# Open .env in any text editor and fill in your values
```

Your `.env` file:
```env
# Database Configuration
DB_USERNAME=root
DB_PASSWORD=your_mysql_password_here

# Email Configuration (Optional)
EMAIL_USERNAME=your-email@gmail.com
EMAIL_PASSWORD=your-app-password
EMAIL_FROM=noreply@highwaytolling.com
EMAIL_ENABLED=false

# Admin account. Leave the password empty to have one created and printed on the first start.
ADMIN_EMAIL=admin@highway.com
ADMIN_PASSWORD=

# Shared by the backend and the IoT simulator. start-project.bat adds one if missing.
IOT_API_KEY=
```

> ⚠️ **Rules:**
> - No quotes around values: `DB_PASSWORD=mypass` ✅ — `DB_PASSWORD="mypass"` ❌
> - No spaces around `=`: `DB_PASSWORD=mypass` ✅ — `DB_PASSWORD = mypass` ❌
> - Never commit `.env` — it is in `.gitignore`

### Admin Account

There is no default admin password. Either set `ADMIN_EMAIL` and `ADMIN_PASSWORD` (at least 8 characters) in `.env`, or leave the password empty: the first start then creates `admin@highway.com` with a random password and prints it once in the backend window.

### Existing Users

Phone numbers no longer work as passwords. Each user needs to set one: with **Forgot password?** on the login page if email is set up, or with a link an admin creates under **Users → Password link**.

---

## 📄 Full Configuration File Contents

### `application.properties` (Main Backend)

```properties
# Application Configuration
spring.application.name=Smart Highway Tolling System
server.port=8080

# MySQL Database Configuration
spring.datasource.url=jdbc:mysql://localhost:3306/tolling_system?createDatabaseIfNotExist=true
spring.datasource.username=${DB_USERNAME:root}
spring.datasource.password=${DB_PASSWORD:}
spring.datasource.driver-class-name=com.mysql.cj.jdbc.Driver

# JPA/Hibernate Configuration
# update = auto-creates and updates schema from entity classes
spring.jpa.hibernate.ddl-auto=update
spring.jpa.show-sql=true
spring.jpa.properties.hibernate.dialect=org.hibernate.dialect.MySQLDialect
spring.jpa.properties.hibernate.format_sql=true

# Logging
logging.level.com.highway.tolling=DEBUG
logging.level.org.springframework.web=INFO
logging.level.org.hibernate.SQL=DEBUG

# Email Configuration (SMTP/Gmail)
spring.mail.host=smtp.gmail.com
spring.mail.port=587
spring.mail.username=${EMAIL_USERNAME:your-email@example.com}
spring.mail.password=${EMAIL_PASSWORD:your-app-password}
spring.mail.properties.mail.smtp.auth=true
spring.mail.properties.mail.smtp.starttls.enable=true
spring.mail.properties.mail.smtp.starttls.required=true
spring.mail.properties.mail.smtp.connectiontimeout=5000
spring.mail.properties.mail.smtp.timeout=5000
spring.mail.properties.mail.smtp.writetimeout=5000

# Email sender
app.email.from=${EMAIL_FROM:noreply@highwaytolling.com}
app.email.enabled=${EMAIL_ENABLED:true}

# Admin account
admin.email=${ADMIN_EMAIL:}
admin.password=${ADMIN_PASSWORD:}

# Shared with the IoT simulator
iot.api-key=${IOT_API_KEY:}
```

> **Notes:**
> - `spring.jpa.show-sql=true` is currently ON — all SQL queries print to the backend terminal. Useful for debugging. Remove or set to `false` before submission for cleaner logs.
> - `${DB_USERNAME:root}` means: use `DB_USERNAME` env var, fall back to `root` if not set.
> - Email is disabled by default in `.env.example` (`EMAIL_ENABLED=false`). Set to `true` and provide Gmail credentials to enable bill notification emails.

---

### `vite.config.js` (React Frontend)

```javascript
import { defineConfig } from 'vite'
import react from '@vitejs/plugin-react'

export default defineConfig({
  plugins: [react()],
  server: {
    port: 3000,
    proxy: {
      '/api': {
        target: 'http://localhost:8080',
        changeOrigin: true,
      }
    }
  }
})
```

> **The proxy is critical.** Without it, every `/api/*` call from the frontend would be blocked by the browser's CORS policy because it originates from Port 3000 but targets Port 8080. The Vite proxy forwards these requests server-side, bypassing CORS entirely during development.

---

### `.env.example` (Template)

```env
# Database Configuration
# INSTRUCTIONS: Copy this file to .env and update with your actual credentials
DB_USERNAME=root
DB_PASSWORD=your_password_here

# Email Configuration (Optional - for future use)
EMAIL_USERNAME=your-email@gmail.com
EMAIL_PASSWORD=your-app-password
EMAIL_FROM=noreply@highwaytolling.com
EMAIL_ENABLED=false

# Admin account. Leave the password empty to have one created and printed on the first start.
ADMIN_EMAIL=admin@highway.com
ADMIN_PASSWORD=

# Shared by the backend and the IoT simulator. start-project.bat adds one if missing.
IOT_API_KEY=
```

---

### `pom.xml` — Maven Dependencies

```xml
<dependencies>
    <!-- Spring Boot Web — REST API, Tomcat server -->
    <dependency>
        <groupId>org.springframework.boot</groupId>
        <artifactId>spring-boot-starter-web</artifactId>
    </dependency>

    <!-- Spring Data JPA — database ORM -->
    <dependency>
        <groupId>org.springframework.boot</groupId>
        <artifactId>spring-boot-starter-data-jpa</artifactId>
    </dependency>

    <!-- MySQL JDBC Driver -->
    <dependency>
        <groupId>com.mysql</groupId>
        <artifactId>mysql-connector-j</artifactId>
        <scope>runtime</scope>
    </dependency>

    <!-- Lombok — reduces boilerplate (optional) -->
    <dependency>
        <groupId>org.projectlombok</groupId>
        <artifactId>lombok</artifactId>
        <optional>true</optional>
    </dependency>

    <!-- DevTools — hot reload during development -->
    <dependency>
        <groupId>org.springframework.boot</groupId>
        <artifactId>spring-boot-devtools</artifactId>
        <scope>runtime</scope>
        <optional>true</optional>
    </dependency>

    <!-- Spring Mail — email notifications -->
    <dependency>
        <groupId>org.springframework.boot</groupId>
        <artifactId>spring-boot-starter-mail</artifactId>
    </dependency>

    <!-- Validation — @Valid @NotNull etc. on DTOs -->
    <dependency>
        <groupId>org.springframework.boot</groupId>
        <artifactId>spring-boot-starter-validation</artifactId>
    </dependency>

    <!-- Test framework -->
    <dependency>
        <groupId>org.springframework.boot</groupId>
        <artifactId>spring-boot-starter-test</artifactId>
        <scope>test</scope>
    </dependency>
</dependencies>
```

---

## 🚀 Step-by-Step Launch

### Step 1 — Get the Project
```bash
git clone https://github.com/AlbertCySe/SHUTS.git
# OR extract the ZIP. Then open the project folder.
```

### Step 2 — Install Prerequisites (First Time Only)
```bash
install-nodejs.bat    # If node/npm not found
fix-maven.bat         # If mvn not found
```

### Step 3 — Set Credentials (First Time Only)
```bash
start-project.bat     # Will prompt for MySQL password on first run
```

### Step 4 — Launch
```bash
start-project.bat     # Starts everything and opens browser
```

**Expected terminal output:**
```
[1/5] Settings
      OK
[2/5] Java, Node.js and MySQL
      OK
[3/5] Building the backend (the first time takes a few minutes)
      OK
[4/5] Website packages
      OK
[5/5] Starting
      Backend   http://localhost:8080   blue window
      Website   http://localhost:3000   yellow window

      Start the vehicle simulator too? Y or N (N after 20 seconds):
```

### Step 5 — (Optional) Launch the IoT Simulator Later
```bash
cd iot-simulator
run-simulator.bat
# Opens telemetry dashboard at http://localhost:8082
```

### Step 6 — First Use
1. Visit http://localhost:3000
2. Create a User account (Register page)
3. Submit a Vehicle ADD Request (Vehicles page)
4. Switch to Admin view → approve the request
5. Recharge the wallet (it starts at ₹0) and approve the recharge as admin
6. GPS simulation begins — watch this month's toll grow on the dashboard

---

## ✅ Post-Launch Verification

| Check | How | Expected |
|-------|-----|---------|
| Backend running | `curl http://localhost:8080/api/users` | `Please log in.` (401) |
| Frontend running | Visit http://localhost:3000 | Login page loads |
| Database connected | Backend terminal | No `Connection refused` errors |
| Simulator running | Visit http://localhost:8082 | Telemetry dashboard loads |
| GPS flowing | Check `location_tracking` table | New rows every few seconds |
| Toll adding up | This month's toll in User Dashboard | Increasing while on highway |

---

## 🔄 Restarting & Stopping

**Restart:** Close the blue and yellow windows → run `start-project.bat` again. It refuses to start a second copy.
**Stop:** Close the blue (backend) and yellow (frontend) terminal windows.
**Data:** All data persists in MySQL between restarts. H2 simulator data persists in `iot_simulator_db.mv.db`.

---

## ❓ Something Not Working?

| Problem | Fix |
|---------|-----|
| Script error | See [Troubleshooting](TROUBLESHOOTING.md) |
| Non-Windows machine | See [Manual Setup](MANUAL_SETUP.md) |
| Want manual control | See [Manual Setup](MANUAL_SETUP.md) |

---

*Setup Guide — Smart Highway Tolling System*
*Maintained by Albert J — [albertcyse@gmail.com](mailto:albertcyse@gmail.com)*
