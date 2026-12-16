# GymSync project context

GymSync is a local gym front-desk application. Operators manage memberships and renewals, check members in and out, record walk-in visits, and build workout plans. The console also covers expiry alerts, exercise management, staff accounts, reports and CSV exports. Admin and staff have different permissions.

## Start safely

Use JDK 17 and Node.js 22 to match CI. Run these commands from the repository root on Linux or macOS.

```bash
./test.sh
GYMSYNC_STORE_FILE=memory ./run.sh --headless
```

Open http://127.0.0.1:8080 and use a demo login shortcut. Memory mode takes precedence over JDBC and discards changes on exit. Omit `--headless` to launch the browser window. See [README.md](README.md) for Windows, Swing, and persistent setup.

For live frontend development, keep the Java server running and use a second terminal.

```bash
npm --prefix frontend ci
npm --prefix frontend run dev
```

Open the URL printed by Vite. It proxies `/api` to port 8080. The Java server itself serves the last build in `frontend/dist/` or the packaged JAR's `/dist`.

## Follow a change through the code

- Start in `frontend/src/App.jsx` for the React application shell, session state, JSON request helper and many feature views. Check `frontend/src/components/` for the dashboard, member drawer, check-ins and walk-ins. Shared controls live in `frontend/src/components/ui/`, with Tailwind styles in `frontend/src/index.css`. The `@` alias resolves to `frontend/src`.
- Trace the request through `GymsyncServer.java` → `handleApi` → the feature route handler. Keep permissions enforced on the server, preserve session and origin checks, and return errors in the JSON `error` field consumed by the UI. `GymsyncCodec.java` handles JSON and CSV cell escaping.
- Read `gymsyncapp.java` even for web-only work. It contains shared models, `BusinessRules`, `SecurityUtil` and `DataRepository` alongside the legacy Swing UI. Changes to shared logic can affect both interfaces.
- For example, a member check-in change spans `MemberCheckInView.jsx`, `/api/checkins`, `handleCheckInRoutes`, and the `MemberCheckIn` model and repository in `gymsyncapp.java`. Check walk-in behavior separately under `/api/walkins`.

## Protect existing data

Treat `gymsync.dat`, its lock file, database files and credentials as private runtime state. Use memory mode or a temporary store for experiments. Persistent first launch requires an admin password of at least 12 characters. Keep demo credentials confined to demo mode.

Local storage defaults to `gymsync.dat`. An existing `gymsync.db` can select SQLite automatically. Choose a backend explicitly if both exist. Switching backends does not migrate records. See `GYMSYNC_STORE_FILE` and `GYMSYNC_DB_URL` in the README.

For persisted field changes, check local round trips in `GymsyncLocalStore.java`, JDBC reads and writes in `DataRepository`, schema setup in `GymsyncJdbcSchema.java`, the optional MySQL script `gymsync_database_schema_and_seed.sql`, and fixtures in `GymsyncDemoSeeds.java`. Test loading older data with a disposable copy.

## Verify before handing off

- Add regression coverage in `GymsyncTest.java`. Run `./test.sh` for Java 17 compilation, unit tests and HTTP integration tests. For permission changes, exercise both allowed and denied requests.
- After frontend changes, run `npm --prefix frontend run build` and smoke-test the affected workflow on port 8080. Include regenerated `frontend/dist/` files, including removed and new hashed assets. CI rebuilds and checks for drift.
- Java sources are listed explicitly in multiple build commands. When adding a source file, check `run.sh`, `run.bat`, `test.sh`, `build-release.ps1` and `.github/workflows/release.yml` for lists that need updating.
