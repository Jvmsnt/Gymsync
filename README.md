# GymSync

GymSync is a front-desk gym operations, membership, and workout-planning console built with a Java 17+ HTTP server ([GymsyncServer.java](GymsyncServer.java)), a React + Vite web frontend (`frontend/`), an optional Java Swing desktop mode ([gymsyncapp.java](gymsyncapp.java)), and a MySQL 8.0+ / SQLite JDBC repository.

## Running GymSync

### Linux / macOS
```bash
# Build and launch the web server + desktop browser window
./run.sh

# Run the HTTP server in headless mode (http://127.0.0.1:8080)
./run.sh --headless

# Optional: run the Java unit and API integration test suite
./test.sh

# Optional: launch the legacy Java Swing desktop UI
javac -encoding UTF-8 -d build -cp "lib/*" GymsyncServer.java gymsyncapp.java
java -Dfile.encoding=UTF-8 -cp "build:lib/*" gymsyncapp --swing
```

### Windows
Double-click `run.bat` (requires JDK 17+ on `PATH`), or use the portable `.zip` / runnable `.jar` built by `build-release.ps1`.

## Demo Operator Accounts
- **Admin Desk:** `admin` / `admin123`
- **Staff Desk:** `staff` / `staff123`

Member accounts (e.g., `carlos_m` / `member123`) are roster-only and blocked from operator sign-in.

## Optional Persistent Database Setup (MySQL / SQLite)
By default, if no JDBC driver JAR is present in `lib/`, GymSync persists all changes automatically to a local `gymsync.dat` file (configurable via `-Dgymsync.store.file=<path>`, or `-Dgymsync.store.file=memory` for ephemeral demo mode). To use MySQL or SQLite instead:

1. Import [gymsync_database_schema_and_seed.sql](gymsync_database_schema_and_seed.sql) into MySQL 8.0+ (or point to a SQLite file).
2. Place the corresponding JDBC driver JAR (`mysql-connector-j-*.jar` or `sqlite-jdbc-*.jar`) into `lib/`.
3. Configure connection environment variables (or JVM `-Dgymsync.db.*` properties) before launching:
   - `GYMSYNC_DB_URL` (e.g., `jdbc:mysql://127.0.0.1:3306/gymsync` or `jdbc:sqlite:gymsync.db`)
   - `GYMSYNC_DB_USER`
   - `GYMSYNC_DB_PASSWORD`

## Rebuilding the Web Frontend
The server serves static assets from `frontend/dist/` (or `/dist` embedded in a release JAR). When modifying `frontend/src/`, rebuild with Node.js:

```bash
npm --prefix frontend ci
npm --prefix frontend run build
```
