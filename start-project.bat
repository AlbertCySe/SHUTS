@echo off
setlocal EnableExtensions DisableDelayedExpansion
rem Builds and starts SHUTS: backend (8080), website (3000) and, if wanted, the simulator (8082).
rem   start-project.bat          asks whether to start the simulator
rem   start-project.bat /sim     starts it without asking
rem   start-project.bat /nosim   does not start it
rem   /quiet                     no questions, no browser, no pause at the end

cd /d "%~dp0"
title SHUTS launcher
color 0A

set "SIM=ask"
set "QUIET="
:args
if "%~1"=="" goto args_done
if /i "%~1"=="/sim" set "SIM=yes"
if /i "%~1"=="/nosim" set "SIM=no"
if /i "%~1"=="/quiet" set "QUIET=1"
shift /1
goto args
:args_done

echo.
echo   SMART HIGHWAY USAGE-BASED TOLLING SYSTEM
echo   SRM Institute of Science and Technology, Trichy - Albert J, MCA
echo.

rem ---------------------------------------------------------------- 1. Settings
echo [1/5] Settings
if exist ".env" goto have_env
echo       First start: your MySQL login is saved in the file .env on this computer.
echo.
set "DB_USER="
set "DB_PASS="
set /p "DB_USER=      MySQL username (Enter for root): "
if not defined DB_USER set "DB_USER=root"
set /p "DB_PASS=      MySQL password: "
setlocal EnableDelayedExpansion
> ".env" echo # Database
>>".env" echo DB_USERNAME=!DB_USER!
>>".env" echo DB_PASSWORD=!DB_PASS!
>>".env" echo.
>>".env" echo # Email (optional)
>>".env" echo EMAIL_USERNAME=your-email@gmail.com
>>".env" echo EMAIL_PASSWORD=your-app-password
>>".env" echo EMAIL_FROM=noreply@highwaytolling.com
>>".env" echo EMAIL_ENABLED=false
endlocal
echo.
:have_env

rem The backend only accepts GPS data from a simulator that knows this key
findstr /r /b /c:"IOT_API_KEY=[0-9A-Za-z]" ".env" >nul
if not errorlevel 1 goto have_key
>>".env" echo.
for /f %%k in ('powershell -NoProfile -Command "[guid]::NewGuid().ToString('N') + [guid]::NewGuid().ToString('N')"') do >>".env" echo IOT_API_KEY=%%k
echo       Simulator key added to .env
:have_key

for /f "usebackq eol=# tokens=1* delims==" %%a in (".env") do set "%%a=%%b"
echo       OK

rem ---------------------------------------------------------------- 2. Programs
echo [2/5] Java, Node.js and MySQL
set "JAVA_VERSION="
for /f "tokens=3" %%v in ('java -version 2^>^&1 ^| findstr /i /c:" version "') do set "JAVA_VERSION=%%~v"
if not defined JAVA_VERSION (
    set "PROBLEM=Java was not found. Install Java 17 or newer from https://adoptium.net/"
    goto failed
)
for /f "tokens=1 delims=.-+" %%v in ("%JAVA_VERSION%") do set "JAVA_MAJOR=%%v"
if %JAVA_MAJOR% LSS 17 (
    set "PROBLEM=Java %JAVA_VERSION% is too old. Install Java 17 or newer from https://adoptium.net/"
    goto failed
)

where node >nul 2>&1
if errorlevel 1 if exist "%ProgramFiles%\nodejs\node.exe" set "PATH=%PATH%;%ProgramFiles%\nodejs"
where node >nul 2>&1
if errorlevel 1 (
    set "PROBLEM=Node.js was not found. Run install-nodejs.bat as administrator, or install it from https://nodejs.org/"
    goto failed
)

rem Another database address can be set in .env as DB_URL
if defined DB_URL goto database_ok
call :port_used 3306
if not errorlevel 1 goto mysql_ok
call :start_mysql
if errorlevel 2 (
    set "PROBLEM=MySQL was not found on this computer. Install MySQL 8 from https://dev.mysql.com/downloads/installer/"
    goto failed
)
if errorlevel 1 (
    set "PROBLEM=MySQL could not be started. Right-click start-project.bat, choose Run as administrator, and answer Yes."
    goto failed
)
set "LEFT=30"
:wait_mysql
call :port_used 3306
if not errorlevel 1 goto mysql_ok
set /a LEFT-=1
if %LEFT% LEQ 0 (
    set "PROBLEM=MySQL was started but does not answer on port 3306. If it uses another port, set DB_URL in .env."
    goto failed
)
ping -n 2 127.0.0.1 >nul
goto wait_mysql

:mysql_ok
set "TRIES=3"
:login
call :login_refused
if errorlevel 1 goto login_ok
if defined QUIET set "TRIES=0"
if %TRIES% LEQ 0 (
    set "PROBLEM=MySQL refuses the username or password in .env. Run this again with the login you use in MySQL Workbench."
    goto failed
)
set /a TRIES-=1
echo.
echo       MySQL refuses the login for "%DB_USERNAME%". Type the login you use in MySQL Workbench.
set "DB_USERNAME="
set "DB_PASSWORD="
set /p "DB_USERNAME=      MySQL username (Enter for root): "
if not defined DB_USERNAME set "DB_USERNAME=root"
set /p "DB_PASSWORD=      MySQL password: "
set "NEW_LOGIN=1"
goto login
:login_ok
if not defined NEW_LOGIN goto database_ok
powershell -NoProfile -Command "$rest = @(Get-Content -LiteralPath .env -Encoding UTF8 | Where-Object { $_ -notmatch '^DB_(USERNAME|PASSWORD)=' }); [IO.File]::WriteAllLines((Join-Path $PWD '.env'), [string[]](@('DB_USERNAME=' + $env:DB_USERNAME; 'DB_PASSWORD=' + $env:DB_PASSWORD) + $rest))" <nul
echo       The new login works and is saved in .env
:database_ok

call :port_used 8080
if not errorlevel 1 (
    set "PROBLEM=Port 8080 is already in use. Close the old backend window and run this again."
    goto failed
)
call :port_used 3000
if not errorlevel 1 (
    set "PROBLEM=Port 3000 is already in use. Close the old website window and run this again."
    goto failed
)
echo       OK

rem ---------------------------------------------------------------- 3. Build
echo [3/5] Building the backend (the first time takes a few minutes)
set "LOG=%TEMP%\shuts-build.log"
call "%~dp0mvnw.cmd" -q clean package -DskipTests >"%LOG%" 2>&1
if not errorlevel 1 goto built
findstr /c:"COMPILATION ERROR" "%LOG%" >nul && goto build_failed
if not exist "C:\maven-portable\apache-maven-3.9.6\bin\mvn.cmd" goto system_maven
call "C:\maven-portable\apache-maven-3.9.6\bin\mvn.cmd" -q clean package -DskipTests >"%LOG%" 2>&1
if not errorlevel 1 goto built
:system_maven
where mvn >nul 2>&1
if errorlevel 1 goto build_failed
call mvn -q clean package -DskipTests >"%LOG%" 2>&1
if not errorlevel 1 goto built
:build_failed
echo.
powershell -NoProfile -Command "Get-Content -LiteralPath $env:LOG -Tail 15"
echo.
echo   Whole log: %LOG%
echo   If Maven could not be downloaded, run fix-maven.bat, or without internet install-maven-offline.bat
set "PROBLEM=The backend could not be built. See the messages above."
goto failed
:built
echo       OK

rem ---------------------------------------------------------------- 4. Website parts
echo [4/5] Website packages
pushd frontend
if not exist "node_modules\" goto install_packages
call npm ls >nul 2>&1
if not errorlevel 1 goto packages_ok
call npm install --no-audit --no-fund
goto packages_done
:install_packages
call npm ci --no-audit --no-fund
:packages_done
if errorlevel 1 (
    popd
    set "PROBLEM=The website packages could not be installed. Check the internet connection."
    goto failed
)
:packages_ok
popd
echo       OK

rem ---------------------------------------------------------------- 5. Start
echo [5/5] Starting
del "target\backend-stopped.txt" >nul 2>&1
start "SHUTS backend - port 8080" cmd /k "color 0B & java -jar target\tolling-system-1.0.0.jar & echo stopped>target\backend-stopped.txt & echo. & echo The backend has stopped. The reason is above."
call :wait_for http://localhost:8080/api/auth/me 90 "target\backend-stopped.txt"
if errorlevel 2 (
    set "PROBLEM=The backend stopped. Its blue window shows why. Often the MySQL password in .env is wrong."
    goto failed
)
if errorlevel 1 (
    set "PROBLEM=The backend does not answer after 3 minutes. Look at its blue window."
    goto failed
)
echo       Backend   http://localhost:8080   blue window

start "SHUTS website - port 3000" cmd /k "color 0E & cd frontend & npm run dev"
call :wait_for http://localhost:3000 30
if errorlevel 1 (
    set "PROBLEM=The website does not answer. Look at its yellow window."
    goto failed
)
echo       Website   http://localhost:3000   yellow window

if "%SIM%"=="ask" if defined QUIET set "SIM=no"
if not "%SIM%"=="ask" goto sim_chosen
echo.
choice /c YN /n /t 20 /d N /m "      Start the vehicle simulator too? Y or N (N after 20 seconds): "
if errorlevel 2 (set "SIM=no") else set "SIM=yes"
:sim_chosen
if not "%SIM%"=="yes" goto ready
if defined QUIET (call "%~dp0iot-simulator\run-simulator.bat" /quiet) else call "%~dp0iot-simulator\run-simulator.bat" /nopause
if errorlevel 1 echo       The simulator did not start. The rest of SHUTS runs without it.

:ready
if not defined QUIET start "" http://localhost:3000
echo.
echo   SHUTS is running. To stop it, close the blue and yellow windows.
if not defined ADMIN_PASSWORD echo   First start? The admin password is shown once in the blue window. Search it for "admin".
echo.
if not defined QUIET pause
exit /b 0

:failed
echo.
echo   PROBLEM: %PROBLEM%
echo.
if not defined QUIET pause
exit /b 1

rem Returns 0 if a program listens on the port
:port_used
netstat -an | findstr /r /c:":%~1 .*LISTENING" >nul
exit /b %errorlevel%

rem Starts the MySQL service. Windows asks for permission unless this window already has administrator rights.
rem Returns 0 when it runs, 1 if it could not be started, 2 if there is no MySQL service.
:start_mysql
echo       MySQL is not running. Starting it. If Windows asks for permission, choose Yes.
powershell -NoProfile -Command "$s = Get-CimInstance Win32_Service | Where-Object PathName -match 'mysqld' | Sort-Object Name -Descending | Select-Object -First 1; if (-not $s) { exit 2 }; try { Start-Service $s.Name -ErrorAction Stop -WarningAction SilentlyContinue } catch { if ($env:QUIET) { exit 1 }; try { Start-Process net.exe -ArgumentList 'start', $s.Name -Verb RunAs -WindowStyle Hidden -Wait -ErrorAction Stop } catch { exit 1 } }; if ((Get-Service $s.Name).Status -ne 'Running') { exit 1 }"
exit /b %errorlevel%

rem Returns 0 if MySQL refuses the login, 1 if it works or cannot be tested (then the backend reports problems)
:login_refused
powershell -NoProfile -Command "$s = Get-CimInstance Win32_Service | Where-Object PathName -match 'mysqld' | Sort-Object Name -Descending | Select-Object -First 1; if ($s.PathName -notmatch '^.?(.+)mysqld\.exe') { exit 1 }; $mysql = $Matches[1] + 'mysql.exe'; if (-not (Test-Path $mysql)) { exit 1 }; $env:MYSQL_PWD = $env:DB_PASSWORD; $answer = & $mysql --no-defaults --protocol=TCP --host=localhost --port=3306 ('--user=' + $env:DB_USERNAME) --execute=quit 2>&1 | Out-String; if ($answer -match 'ERROR 1045') { exit 0 }; exit 1" <nul
exit /b %errorlevel%

rem Address, attempts of about 2 seconds, optional file that says the program stopped.
rem Returns 0 when the address answers, 1 after the last attempt, 2 if the program stopped.
:wait_for
set /a LEFT=%~2
:wait_again
curl -s -o nul --max-time 3 "%~1"
if not errorlevel 1 exit /b 0
if not "%~3"=="" if exist "%~3" exit /b 2
set /a LEFT-=1
if %LEFT% LEQ 0 exit /b 1
ping -n 2 127.0.0.1 >nul
goto wait_again
