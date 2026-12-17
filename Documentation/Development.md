# Developing GymSync

Run commands from the repository root. The [quick start](../README.md) uses the committed web build.

- Java development requires JDK 17 or newer.
- Frontend development requires Node.js 22.18 or later in the 22.x series, or Node.js 24 or newer.

## Run the web app locally

On macOS or Linux, start the Java server with disposable data in one terminal.

```sh
GYMSYNC_STORE_FILE=memory ./run.sh --headless
```

In another terminal, install the frontend dependencies and start Vite.

```sh
npm --prefix frontend ci
npm --prefix frontend run dev
```

Open the URL Vite prints. It proxies `/api` to port 8080, so check that GymSync started on that port. For dashboard previews with synthetic data, open `/dashboard.html` on the Vite server.

## Where to make changes

| Area | Starting point |
| --- | --- |
| Java launchers | [GymsyncServer.java](../backend/src/GymsyncServer.java) handles HTTP and sessions. [DeskRoutes](../backend/src/DeskRoutes.java) handles authenticated operations. [gymsyncapp.java](../backend/src/gymsyncapp.java) assembles the Swing tabs in FrontDeskTabs, AdminTabs and WorkoutTabs. Add new production Java files to [sources.txt](../sources.txt) for both launchers and release builds. |
| Pricing | [RateTier](../backend/src/RateTier.java) defines charges and ID requirements. The web desk reads `/api/rates`. Walk-in fees can be overridden manually. |
| Renewals | [Renewal](../backend/src/Renewal.java) previews the next pass. Both desks submit the preview revision to prevent duplicate extensions. Older clients may omit it. |
| Check-ins | [CheckInPlanner](../backend/src/CheckInPlanner.java) selects the workout day and station slots. [DataRepository](../backend/src/DataRepository.java) validates the visit. [JdbcWrites](../backend/src/JdbcWrites.java) saves the JDBC plan, visit, and slots in one transaction. |
| React views | [Features](../frontend/src/features) groups members, visits, and workouts. [Components](../frontend/src/components) contains the dashboard and shared controls. |
| Browser state | [api.js](../frontend/src/lib/api.js) handles HTTP requests. [workspace.js](../frontend/src/lib/workspace.js) keeps confirmed member changes visible during refreshes. |

The [archive](archive) contains the original roadmap and initial QA report.

## Test and build

Run the [Java unit and HTTP tests](../backend/test/GymsyncTest.java) on macOS or Linux.

```sh
./test.sh
```

For the optional [SQLite regression](../backend/test/SQLiteRegression.java), put the Xerial SQLite JDBC driver in `lib/` and run these commands after `./test.sh`. The [verification workflow](../.github/workflows/release.yml) pins the version and checksum.

```sh
javac --release 17 -cp "test-build:lib/*" -d test-build backend/test/SQLiteRegression.java
java -ea -cp "test-build:lib/*" SQLiteRegression
```

After installing frontend dependencies, run the frontend checks.

```sh
npm --prefix frontend run lint
npm --prefix frontend test
npm --prefix frontend run build
```

Commit any changes to `frontend/dist/`. The Java server serves those files directly, and release builds embed them under `/dist` in the JAR.

## Browser tests

The [Playwright suite](../tests/browser) checks pricing, registration, renewals, check-in, workout planning, the dashboard, and exercise demos against a temporary SQLite database.

Use Node.js 24 and JDK 17 or newer. After installing frontend dependencies, run these setup commands from the repository root on macOS or Linux.

```sh
npm --prefix tests/browser ci
tests/browser/node_modules/.bin/playwright install chromium --only-shell
curl -fsSL https://repo.maven.apache.org/maven2/org/xerial/sqlite-jdbc/3.49.1.0/sqlite-jdbc-3.49.1.0.jar -o lib/sqlite-jdbc.jar
```

Run `npm --prefix tests/browser test -- --doctor` to check startup, sign-in and seeded exercises without starting the member journey. See the [feature map](../tests/browser/features/README.md) for the screens and expected records.

Run the suite with `npm --prefix tests/browser test`. It builds the app, starts a local server, and prints the temporary directory containing screenshots and database checks. To use an existing SQLite JDBC 3.49.1.0 driver, skip the download and set `SQLITE_JAR` to its absolute path.

## Windows releases

Use JDK 25 to match CI. In PowerShell, run `npm --prefix frontend ci` and then [`./build-release.ps1`](../build-release.ps1). The script replaces `build-stage/` and `release/` and produces a portable Windows ZIP with Java bundled and a runnable JAR for Java 17 or newer.
