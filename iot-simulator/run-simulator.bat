@echo off
setlocal EnableExtensions DisableDelayedExpansion
rem Starts the vehicle simulator (port 8082) and opens its dashboard.
rem   /nopause   returns without waiting for a key
rem   /quiet     also does not open the browser

cd /d "%~dp0"
set "QUIET="
set "NOPAUSE="
:args
if "%~1"=="" goto args_done
if /i "%~1"=="/nopause" set "NOPAUSE=1"
if /i "%~1"=="/quiet" set "QUIET=1"
if /i "%~1"=="/quiet" set "NOPAUSE=1"
shift /1
goto args
:args_done
if not defined NOPAUSE title SHUTS simulator launcher
if not defined NOPAUSE color 0B
if not defined NOPAUSE echo.
if not defined NOPAUSE echo   SHUTS VEHICLE SIMULATOR
if not defined NOPAUSE echo.

rem Two simulators would fight over the same database file
call :port_used 8082
if errorlevel 1 goto not_running
echo       The simulator is already running.
goto ready
:not_running

rem The demo has its own key and files. Ask the backend, in case this was started by hand.
if not defined SPRING_PROFILES_ACTIVE curl -s --max-time 5 http://localhost:8080/api/auth/demo | findstr /c:"shuts.demo" >nul && set "SPRING_PROFILES_ACTIVE=demo"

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

if "%SPRING_PROFILES_ACTIVE%"=="demo" goto have_key
if defined IOT_API_KEY goto have_key
findstr /r /b /c:"IOT_API_KEY=[0-9A-Za-z]" "..\.env" >nul 2>&1
if not errorlevel 1 goto have_key
set "PROBLEM=SHUTS is not running. Start it first with start-project.bat in the main folder."
goto failed
:have_key

call :port_used 8080
if errorlevel 1 if not defined QUIET echo       The backend is not running yet. The simulator waits for it: run start-project.bat

rem Building is slow, so it is only done if the simulator changed since the last build
set "JAR=target\iot-simulator-1.1.0.jar"
set "LAST="
call :read_sources
if exist "target\shuts-build.txt" set /p LAST=<"target\shuts-build.txt"
call :read_built "%JAR%"
if not defined SOURCES goto build
if not exist "%JAR%" goto build
if "%LAST%"=="%BUILT%" goto built
:build
echo       Building the simulator (the first time takes a few minutes)

rem The wrapper downloads Maven on first use. Without internet, use an installed one.
set "MVN=%~dp0..\mvnw.cmd"
call "%MVN%" -v >nul 2>&1
if not errorlevel 1 goto have_maven
set "MVN=mvn"
where mvn >nul 2>&1
if not errorlevel 1 goto have_maven
set "PROBLEM=Maven could not be downloaded. Check the internet connection."
goto failed
:have_maven
set "LOG=%TEMP%\shuts-simulator-build.log"
call "%MVN%" -q clean package -Dmaven.test.skip=true >"%LOG%" 2>&1
if errorlevel 1 (
    set "PROBLEM=The simulator could not be built. The reason is in %TEMP%\shuts-simulator-build.log"
    goto failed
)
call :read_built "%JAR%"
>"target\shuts-build.txt" echo %BUILT%
:built

del "target\simulator-stopped.txt" >nul 2>&1
start "SHUTS simulator - port 8082" cmd /k "color 0D & java -XX:TieredStopAtLevel=1 -jar %JAR% & echo stopped>target\simulator-stopped.txt & echo. & echo The simulator has stopped. The reason is above."
set /a LEFT=120
:wait_again
curl -s -o nul --connect-timeout 0.5 --max-time 5 http://127.0.0.1:8082
if not errorlevel 1 goto ready
if exist "target\simulator-stopped.txt" (
    set "PROBLEM=The simulator stopped. Its purple window shows why."
    goto failed
)
set /a LEFT-=1
if %LEFT% LEQ 0 (
    set "PROBLEM=The simulator does not answer. Look at its purple window."
    goto failed
)
ping -n 2 127.0.0.1 >nul
goto wait_again

:ready
if not defined QUIET start "" http://localhost:8082
echo       Simulator http://localhost:8082   purple window
echo       Before closing it, press Stop All in the dashboard. Open trips raise alerts otherwise.
if not defined NOPAUSE echo.
if not defined NOPAUSE pause
exit /b 0

:failed
echo.
echo   PROBLEM: %PROBLEM%
echo.
if not defined NOPAUSE pause
exit /b 1

rem Sets SOURCES to a short code for the program's files. It changes when a file is changed, added or removed.
:read_sources
set "SOURCES="
for /f %%h in ('powershell -NoProfile -Command "$list = Get-ChildItem src\main, pom.xml -Recurse -File | ForEach-Object { $_.FullName + $_.Length + $_.LastWriteTimeUtc.Ticks }; [BitConverter]::ToString([Security.Cryptography.SHA256]::Create().ComputeHash([Text.Encoding]::UTF8.GetBytes(-join $list)))"') do set "SOURCES=%%h"
exit /b 0

rem Sets BUILT to what the built file was made from: the code above, and the file's own size and time
:read_built
set "BUILT="
for %%f in ("%~1") do set "BUILT=%SOURCES% %%~zf %%~tf"
exit /b 0

rem Returns 0 if a program listens on the port
:port_used
netstat -an | findstr /r /c:":%~1 .*LISTENING" >nul
exit /b %errorlevel%
