# GymSync project context

GymSync is a local gym front-desk application. Operators manage memberships and renewals, check members in and out, record walk-in visits, and build workout plans. The console also covers expiry alerts, exercise management, staff accounts, reports and CSV exports. Admin and staff have different permissions.

## Start safely

Use JDK 17 and Node.js 22 to match CI. Run these commands from the repository root on Linux or macOS.

```bash
./test.sh
GYMSYNC_STORE_FILE=memory ./run.sh --headless
```

Open http://127.0.0.1:8080 and use a demo login shortcut. Memory mode takes precedence over JDBC and discards changes on exit. Omit `--headless` to launch the browser window. See the [quick start](README.md) for Windows and the [setup guide](Documentation/Setup.md) for Swing and persistent storage.

For live frontend development, keep the Java server running and use a second terminal.

```bash
npm --prefix frontend ci
npm --prefix frontend run dev
```

Open the URL printed by Vite. It proxies `/api` to port 8080. The Java server itself serves the last build in `frontend/dist/` or the packaged JAR's `/dist`.

## Follow a change through the code

- Start in `frontend/src/App.jsx` for session state and navigation. The HTTP client lives in `frontend/src/lib/api.js`. Look under `frontend/src/features/` for members, visits and workouts, and `frontend/src/components/` for the dashboard and shared controls.
- Follow requests through `backend/src/GymsyncServer.java` from `handleApi` to the feature route. Preserve permissions, session and origin checks, and JSON errors in the `error` field. `GymsyncCodec.java` handles JSON and CSV cell escaping.
- Both the web desk and Swing client (`gymsyncapp.java`) use the models and `DataRepository` in `backend/src/`. For check-ins, trace `MemberCheckInView.jsx` through `/api/checkins` to `CheckInPlanner` and `VisitWrites`. Check walk-ins separately under `/api/walkins`.

## Protect existing data

Treat `gymsync.dat`, its lock file, database files and credentials as private runtime state. Use memory mode or a temporary store for experiments. Persistent first launch requires an admin password of at least 12 characters. Keep demo credentials confined to demo mode.

Local storage defaults to `gymsync.dat`. An existing `gymsync.db` can select SQLite automatically. Choose a backend explicitly if both exist. Switching backends does not migrate records. See `GYMSYNC_STORE_FILE` and `GYMSYNC_DB_URL` in the [storage settings](Documentation/Setup.md#storage).

For persisted field changes, check local round trips in `GymsyncLocalStore.java`, JDBC reads and writes in `DataRepository`, schema setup in `GymsyncJdbcSchema.java`, the optional MySQL script `gymsync_database_schema_and_seed.sql`, and fixtures in `GymsyncDemoSeeds.java`. Test loading older data with a disposable copy.

## Verify before handing off

- Add Java regressions under `backend/test/`. Run `./test.sh` for Java 17 compilation, unit tests and HTTP integration tests. For permission changes, exercise both allowed and denied requests.
- Add each production Java source to `sources.txt`. The launchers, tests, browser verification and release build share this list.
- Follow [AGENTS.md](AGENTS.md) for frontend lint, tests, build, committed assets and the isolated browser journey.
