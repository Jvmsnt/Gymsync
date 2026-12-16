---
name: verify-gymsync
description: Verify GymSync's web desk in Chromium after changes to the dashboard, registration, pricing, renewals, check-ins or workout planning and exercise demos. Compare the visible results with a disposable SQLite database.
---

## Launch

Use a POSIX shell from the checkout root with JDK 17+, Node 24, npm and Chromium system libraries. Install once per checkout. The SQLite driver matches the repository regression suite and the runner verifies its SHA-256 before executing it.

```sh
skill=.cursor/skills/verify-gymsync
npm --prefix frontend ci
npm --prefix "$skill" ci
"$skill/node_modules/.bin/playwright" install chromium --only-shell
export SQLITE_JAR="$skill/node_modules/sqlite-jdbc.jar"
curl -fsSL https://repo.maven.apache.org/maven2/org/xerial/sqlite-jdbc/3.49.1.0/sqlite-jdbc-3.49.1.0.jar -o "$SQLITE_JAR"
```

In a new shell set SQLITE_JAR again or point it at an existing copy. Each invocation below compiles the production files in `backend/src/` listed in `sources.txt` into a new temporary directory, launches Java on a loopback port assigned by the OS, creates a clean SQLite roster and signs into a fresh browser as the initial administrator. GymSync supplies the exercise library. The browser blocks off-origin resources, so external fonts can fall back to local fonts. Parallel runs use distinct databases, ports, profiles and evidence folders.

## Doctor

Run `.cursor/skills/verify-gymsync/verify.mjs --doctor` to stop after sign-in and read-only checks. Require “Doctor passed” and exit 0. The check uses the spawned JVM's URL, compares the served index with the new build, waits for the dashboard search box after workspace loading, verifies SQLite mode and the authenticated admin, and checks for seeded exercises. It never connects to an existing desk.

## Drive

Run `.cursor/skills/verify-gymsync/verify.mjs`. The same doctor runs first. Follow [the map](features/README.md) for the seven parts of the journey. Inspect the failing step before changing selectors or expectations. This covers the web desk with SQLite. Swing, MySQL and other entry points require separate evidence.

## Evidence

Read the printed Evidence directory under the OS temporary directory. Require exit 0, a passed.txt containing desk, nine numbered screenshots with matching accessibility snapshots, and sqlite.json with the three saved cycles, open visit, plan and reservations. A doctor-only run writes doctor instead. On failure inspect stderr and failure.png if available. Copy evidence to durable storage before the OS clears temporary files. Never commit screenshots or database files.

## Cleanup

The runner closes its browser and read-only database connection, stops only its own JVM and removes the scratch directory on completion or a caught error. Keep the separate proof directory. After a forced interruption check the logged PID and command line before stopping a leftover child. Never kill Java by name.

## Helpers

The executable verify.mjs owns launch, checks and teardown. It calls the desk.mjs module for Playwright actions and SQLite assertions. Use the two commands above from the repository root.
