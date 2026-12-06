@echo off
cd /d "%~dp0"
if not exist build mkdir build
javac -d build -cp "lib/*" GymsyncServer.java gymsyncapp.java
if %errorlevel% neq 0 (
    echo Build failed.
    pause
    exit /b %errorlevel%
)
start "" javaw -cp "build;lib/*" GymsyncServer
