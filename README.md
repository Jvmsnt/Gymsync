# GymSync

GymSync is a front-desk gym operations, membership, and workout-planning console built with a Java 17+ HTTP server ([GymsyncServer.java](backend/src/GymsyncServer.java)), a React + Vite web frontend (`frontend/`), an optional Java Swing desktop mode ([gymsyncapp.java](backend/src/gymsyncapp.java)), and a MySQL 8.0+ / SQLite JDBC repository.

See the [exercise guide and media credits](Documentation/ExerciseDemos.md) for offline playback and the noncommercial rowing clip.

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
mkdir -p build
javac --release 17 -encoding UTF-8 -d build -cp "lib/*" @sources.txt
java -Dfile.encoding=UTF-8 -cp "build:lib/*" gymsyncapp --swing
```

### Windows
Double-click `run.bat` (requires JDK 17+ on `PATH`), or use the portable `.zip` / runnable `.jar` built by `build-release.ps1`.

## First launch and storage

In the window GymSync opens, enter and confirm a password of at least 12 characters with no spaces at either end. Choose **Save & Open Desk Console**. On later launches, sign in as **admin** with that password. If you close setup before saving, restart GymSync to open a new setup window.

For headless or unattended setup, supply `GYMSYNC_INITIAL_ADMIN_PASSWORD` through the process environment for the first launch only. The optional Swing client uses a desktop dialog. Existing installations using the original demo admin password also prompt for a replacement. The original demo operator passwords are disabled in persistent mode. Reset the staff password under Staff & Accounts.

- Local mode stores the roster and exercise library in gymsync.dat in the working directory. Set GYMSYNC_STORE_FILE or -Dgymsync.store.file=<path> to choose a file. Run one instance per file. Back it up before upgrading. If loading fails, check the configured path and restore a good backup.
- For SQLite or MySQL put the driver and its dependencies in lib/ and set GYMSYNC_DB_URL (for example jdbc:sqlite:gymsync.db or jdbc:mysql://127.0.0.1:3306/gymsync). Set GYMSYNC_DB_USER and GYMSYNC_DB_PASSWORD for MySQL. The equivalent JVM properties are gymsync.db.url, gymsync.db.user and gymsync.db.password.
- For MySQL create the database first. [The optional MySQL schema](gymsync_database_schema_and_seed.sql) creates missing tables with indexes and refreshes the reporting view. It preserves existing rows and leaves account setup to the application.
- An explicit JDBC URL selects JDBC. With no settings, an existing gymsync.db selects SQLite. If both default files exist, choose one explicitly. A connection failure stops startup. Switching backends does not migrate records.

## Disposable demo

Set GYMSYNC_STORE_FILE=memory (or -Dgymsync.store.file=memory) to start with sample operators, members and visits. This mode takes precedence over JDBC and discards changes at exit. On Linux or macOS run **GYMSYNC_STORE_FILE=memory ./run.sh**. On Windows run **set GYMSYNC_STORE_FILE=memory** in Command Prompt before run.bat. Login shortcuts are available in demo mode.

## Rebuilding the Web Frontend
The server serves static assets from `frontend/dist/` (or `/dist` embedded in a release JAR). When modifying `frontend/src/`, rebuild with Node.js 22.18+ (22.x) or 24+ and commit the resulting frontend/dist files:

```bash
npm --prefix frontend ci
npm --prefix frontend run lint
npm --prefix frontend test
npm --prefix frontend run build
```

For live development, start the headless server, then run `npm --prefix frontend run dev`. Vite proxies `/api` to port 8080. Open `/dashboard.html` on the Vite server to preview the dashboard with synthetic data.

## Project layout

- [backend/src](backend/src) contains the shared Java models, persistence, HTTP server and Swing desktop. [backend/test](backend/test) contains the Java and SQLite suites.
- [frontend/src/features](frontend/src/features) groups member, visit and workout views. Shared controls live in [components](frontend/src/components), and the HTTP client and workspace state live in [lib](frontend/src/lib).
- [Documentation/archive](Documentation/archive) preserves the original roadmap and initial QA report as historical records.

## Where to change a rule

- Both desks use the records in `backend/src/`. The Swing window lives in `gymsyncapp.java`. HTTP routing lives in `GymsyncServer.java`. Add production Java files to `sources.txt` for both launchers and the packaged build.
- `RateTier` defines standard charges and proof requirements. The browser reads them from `/api/rates`. Existing manual walk-in fee overrides remain available.
- `Renewal` previews the next pass. The desks send the preview revision when saving so an outdated confirmation cannot extend a pass twice. Older clients can still submit a renewal without a revision.
- `CheckInPlanner` chooses the split day and station slots. `DataRepository` publishes the visit after validation. `VisitWrites` commits the generated plan, visit and slots together for JDBC.
- `frontend/src/lib/workspace.js` retains confirmed member changes while individual datasets refresh.

## Verification

Follow [verify-gymsync](.cursor/skills/verify-gymsync/SKILL.md) for the Chromium desk journey using a disposable SQLite database. The runner checks the new build, signs in and compares visible changes with saved records.

Run `./test.sh` for the Java suite. The optional SQLite regression uses a temporary database and a separate Xerial SQLite JDBC driver. After the Java suite, run these commands on Linux or macOS with the driver in `lib/`. The verification workflow pins the tested driver version and checksum.

```bash
javac --release 17 -cp "test-build:lib/*" -d test-build backend/test/SQLiteRegression.java
java -ea -cp "test-build:lib/*" SQLiteRegression
```
