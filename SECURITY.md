# Security Policy

The Smart Highway Usage-Based Tolling System is designed primarily as an academic and demonstration project. Please do not run it as a public, unauthenticated service without implementing proper security hardening.

## Supported Versions

Security fixes and updates are handled on the default `main` branch until formal releases are cut.

## Deployment Guidance

*   **Demo Mode:** Its logins are public, on purpose. It therefore uses a database of its own and refuses to start with MySQL or on an address that others can reach. Never use it for real data.
*   **Admin Account:** Outside the demo there is no default password. Set `ADMIN_EMAIL` and `ADMIN_PASSWORD` in `.env`, or use the random password printed on the first start.
*   **Simulator Key:** `IOT_API_KEY` lets the simulator send GPS data for every vehicle. Keep it as private as a password.
*   **Simulator Controls:** The simulator has no login, so it only accepts connections from the same computer. Do not expose port 8082.
*   **Only This Computer:** The backend listens on `127.0.0.1`. Keep that when a reverse proxy runs on the same machine. Change `SERVER_ADDRESS` only behind HTTPS and a firewall.
*   **Use HTTPS:** Serve the frontend and backend through a trusted reverse proxy (like Nginx, Traefik, or Cloudflare Tunnel) with HTTPS enabled when exposing the app beyond `localhost`.
*   **Internal-Only Ports:** Keep MySQL (3306), the Main Backend (8080), and the IoT Simulator (8082) internal-only. Only expose the frontend or your reverse proxy to the outside world.
*   **Protect Secrets:** Strictly protect your `.env` file. It contains your `DB_PASSWORD` and email credentials. 
*   **Protect Data Files:** Secure the MySQL data directory and the IoT simulator's embedded files (`iot-simulator/data/iot_simulator_db.mv.db` and `vehicle-state.json`).
*   **Sessions:** Logins use a server session in an `HttpOnly` cookie. Set `COOKIE_SECURE=true` when the site runs on HTTPS.

## Publishing A Fork

Before pushing a public fork of this repository, ensure you have not accidentally staged sensitive information.

Run the following checks:
```bash
git status --short
git check-ignore -v .env iot-simulator/data/iot_simulator_db.mv.db
```

Only `.env.example`, documentation, source code, and static assets should be committed. **Never commit:**
*   Live `.env` values
*   The `iot-simulator/data/` directory contents
*   Any generated `.jar` files or `node_modules/`

## Reporting

If you discover a security vulnerability within this project, please report it privately via a GitHub security advisory if available, or by opening a minimal issue that describes the context without disclosing direct exploit details. You may also contact the maintainer directly.
