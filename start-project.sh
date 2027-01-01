#!/bin/sh
# Builds and starts SHUTS on macOS and Linux: backend (8080), website (3000) and vehicle simulator (8082).
#   sh start-project.sh           demo with sample data and logins, or MySQL if there is a .env file
#   sh start-project.sh --demo    demo, even if there is a .env file
#   --nosim                       without the simulator
# Ctrl+C stops everything. What the programs print goes to target/*.log

cd "$(dirname "$0")" || exit 1
ROOT=$PWD
MODE=demo
[ -f .env ] && MODE=mysql
SIM=yes
for arg in "$@"; do
    case "$arg" in
        --demo) MODE=demo ;;
        --nosim) SIM=no ;;
        *) echo "Unknown option: $arg"; exit 1 ;;
    esac
done

fail() { echo; echo "  PROBLEM: $1"; echo; exit 1; }
answers() { curl -s -o /dev/null --max-time 3 "$1"; }
# Address, process, log file: waits up to 3 minutes, and stops early if the process ends
wait_for() {
    left=90
    until answers "$1"; do
        kill -0 "$2" 2>/dev/null || { tail -n 20 "$3"; fail "It stopped. The reason is above, or in $3"; }
        left=$((left - 1))
        [ $left -gt 0 ] || fail "No answer from $1. Look in $3"
        sleep 2
    done
}

echo "[1/4] Java and Node.js"
JAVA=$(java -version 2>&1 | sed -n 's/.* version "\([0-9]*\).*/\1/p')
[ "${JAVA:-0}" -ge 17 ] || fail "Java 17 or newer is needed: https://adoptium.net/"
NODE=$(node -v 2>/dev/null | sed 's/^v\([0-9]*\).*/\1/')
[ "${NODE:-0}" -ge 18 ] || fail "Node.js 18 or newer is needed: https://nodejs.org/"
for port in 8080 3000; do
    answers "http://localhost:$port" && fail "Port $port is already in use. Is SHUTS still running?"
done

if [ $MODE = demo ]; then
    export SPRING_PROFILES_ACTIVE=demo
    unset IOT_API_KEY
else
    unset SPRING_PROFILES_ACTIVE
    # The backend only accepts GPS data from a simulator that knows this key
    grep -q '^IOT_API_KEY=[0-9A-Za-z]' .env || printf '\nIOT_API_KEY=%s\n' "$(od -An -N32 -tx1 /dev/urandom | tr -d ' \n')" >> .env
fi

echo "[2/4] Building (the first time takes a few minutes)"
LOG=$(mktemp)
# Folder, name
build() {
    (cd "$1" && "$ROOT/mvnw" -q clean package -DskipTests) > "$LOG" 2>&1 && return
    tail -n 25 "$LOG"
    fail "The $2 could not be built. See above, or the whole log: $LOG"
}
build . backend
[ $SIM = no ] || build iot-simulator simulator
rm -f "$LOG"
(
    cd frontend || exit 1
    if [ ! -d node_modules ]; then npm ci --no-audit --no-fund
    elif ! npm ls >/dev/null 2>&1; then npm install --no-audit --no-fund
    fi
) || fail "The website packages could not be installed."

PIDS=
trap 'trap - EXIT; kill $PIDS 2>/dev/null; echo; echo "SHUTS has stopped."' EXIT
trap 'exit 0' INT TERM

echo "[3/4] Starting the backend and the website"
java -jar target/tolling-system-1.0.0.jar > target/backend.log 2>&1 &
PIDS="$!"
wait_for http://localhost:8080/api/auth/me $! target/backend.log
(cd frontend && exec node node_modules/vite/bin/vite.js) > target/website.log 2>&1 &
PIDS="$PIDS $!"
wait_for http://localhost:3000 $! target/website.log

if [ $SIM = yes ]; then
    echo "[4/4] Starting the simulator"
    (cd iot-simulator && exec java -jar target/iot-simulator-1.1.0.jar) > target/simulator.log 2>&1 &
    PIDS="$PIDS $!"
    wait_for http://localhost:8082 $! target/simulator.log
fi

echo
echo "  SHUTS is running at http://localhost:3000   Ctrl+C stops it."
if [ $MODE = demo ]; then
    echo "  User login:   user@shuts.demo    user1234"
    echo "  Admin login:  admin@shuts.demo   admin1234"
    echo "  To start over with fresh sample data, stop SHUTS and delete the folder demo-data."
elif grep -q '^ADMIN_PASSWORD=.' .env; then
    echo "  The admin login is in .env (ADMIN_EMAIL and ADMIN_PASSWORD)."
else
    echo "  First start? The admin login is shown once in target/backend.log"
fi
wait
