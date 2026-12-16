@echo off
cd /d "%~dp0"
if not exist build mkdir build
javac -encoding UTF-8 -d build -cp "lib/*" GymsyncServer.java ApiResponses.java gymsyncapp.java GymsyncCodec.java DesktopLauncher.java GymsyncLocalStore.java GymsyncJdbcSchema.java GymsyncDemoSeeds.java MembershipReport.java
if %errorlevel% neq 0 (
    echo Build failed.
    pause
    exit /b %errorlevel%
)
start "" javaw -Dfile.encoding=UTF-8 -cp "build;lib/*" GymsyncServer %*
