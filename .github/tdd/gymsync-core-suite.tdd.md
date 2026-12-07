# TDD Evidence Report: GymSync Core Suite & Password/Session Hardening

## 1. Source Plan & User Journeys
Journeys were derived during this `/tdd-workflow` run against `GymsyncServer.java`, `gymsyncapp.java`, and `gymsync_database_schema_and_seed.sql`:

1. **Front Desk Rates & Renewals (`BusinessRules`)**: As an operator, I want rate normalization, discount ID requirements, renewal windows, and rule-based workout generation to follow deterministic rules.
2. **Repository & Floor Scheduling (`DataRepository`)**: As an operator, I want atomic member registration + walk-in upgrades, newest-first walk-in/check-in ordering, and conflict-free single-user machine station reservations.
3. **HTTP API Auth, RBAC & Safe Serialization (`GymsyncServer`)**: As an operator, I want unauthenticated API calls rejected (`401`), Staff vs. Admin permissions enforced (`403`), missing deletions to return `404`, JSON strings with brackets/tabs escaped safely, and CSV exports to neutralize spreadsheet formulas.
4. **Credential & Session Hardening (`SecurityUtil`, `DataRepository`, `GymsyncServer`)**:
   - As an operator/member, I want passwords stored with unique per-user salted PBKDF2-HMAC-SHA256 (`pbkdf2$65536$...`), with transparent rehash on login for legacy SHA-256 database rows.
   - As an administrator, I want rotating an operator's password via `PUT /api/staff/{id}` to revoke their existing session cookies immediately (`401`).
   - As a security reviewer, I want HTTP security headers (`nosniff`, `DENY`, `no-referrer`, `no-store`), cross-origin/cross-port CSRF blocking (`403`), login brute-force rate limiting (`429`), session TTL/idle expiration (`401`), generic `500` responses, and `http`/`https`-only Swing GIF downloads.
5. **Zero-Config Local Persistence (`DataRepository`)**:
   - As a front-desk operator without MySQL/SQLite JDBC installed, I want members, memberships, exercises, workout plans, walk-ins, and floor check-ins persisted atomically to `gymsync.dat` across restarts.

## 2. Task Execution Summary (RED -> GREEN -> REFACTOR)

- **RED Checkpoint (`75c2e9b`)** — `test: add GymsyncTest suite and reproducers for salted hashing and session revocation`
  - Command: `./test.sh` (`javac -encoding UTF-8 -Xlint:all -d test-build -cp "lib/*" GymsyncServer.java gymsyncapp.java GymsyncTest.java && java -ea -Dfile.encoding=UTF-8 -cp "test-build:lib/*" GymsyncTest`)
  - Output excerpt:
    ```text
    [FAIL] testPasswordsUseUniqueSaltedPbkdf2AndUpgradeLegacySha256 -> AssertionError: New password hash must use pbkdf2$ format, got: a7d4de3ec02f74f41957baa2a3307d08a03287fd720d44e98502f07d4fac2f61
    [FAIL] testPasswordRotationRevokesOperatorSessions -> AssertionError: Old operator session cookie must be revoked (401) immediately after password change (expected=401, actual=200)
    GymsyncTest summary: 9 passed, 2 failed
    ```

- **GREEN Checkpoint (`9f5017e`)** — `fix: salt passwords with PBKDF2 and revoke operator sessions on password change`
  - Implemented `PBKDF2WithHmacSHA256` (`65536` iterations, 16-byte `SecureRandom` salt, constant-time `MessageDigest.isEqual` verification) and transparent legacy SHA-256 upgrade in `gymsyncapp.SecurityUtil` / `DataRepository`, widened `password_hash` to `VARCHAR(255)`, and revoked active sessions for rotated accounts in `GymsyncServer` `PUT /api/staff/{id}`.
  - Command: `./test.sh && mkdir -p build && javac -encoding UTF-8 -Xlint:all -d build -cp "lib/*" GymsyncServer.java gymsyncapp.java`
  - Output excerpt:
    ```text
    GymsyncTest summary: 11 passed, 0 failed
    ```

- **REFACTOR Checkpoint (`a254741`)** — `refactor: add clean server lifecycle, CI test gate, and TDD evidence report`
  - Extracted `GymsyncServer.RunningServer implements AutoCloseable` and `GymsyncServer.startServer(int, boolean)` so tests run on an ephemeral port (`0`) and stop cleanly without `System.exit(0)`.
  - Wired `GymsyncTest` into `.github/workflows/release.yml` and documented `./test.sh` in `README.md`.
  - Command: `time ./test.sh` -> `11 passed, 0 failed` in `4.636s` (exit code `0`).

- **Security Hardening + Local Persistence Feature (RED -> GREEN, pending Gate 2 commit)**
  - RED (`./test.sh`): `11 passed, 5 failed` (`testLocalDiskPersistenceAcrossRestarts`, `testSecurityHeadersAndGeneric500`, `testCrossOriginCsrfBlockedOnMutatingEndpoints`, `testLoginRateLimitingLockout`, `testSessionIdleExpiration`).
  - GREEN (`./test.sh && javac -Xlint:all ...`): `16 passed, 0 failed`, 0 compiler warnings, plus live `/api/health` smoke check (`{"jdbcConnected":false,"isMySql":false,"persistent":true,"dbLabel":"Local Disk"}`).

## 3. Test Specification

| # | What is guaranteed | Test method | Type | Result | Evidence |
|---|--------------------|-------------|------|--------|----------|
| 1 | Rate normalization, discount ID flags, and walk-in/monthly fee tiers match business rules | `GymsyncTest:testRateNormalizationAndFees` | unit | PASS | `./test.sh` |
| 2 | Active renewals extend from `latestEndDate`; expired/null passes start today | `GymsyncTest:testRenewalDateCalculation` | unit | PASS | `./test.sh` |
| 3 | Rule-based plans apply Bulk/Cutting volume and `includeMachines=false` excludes machines | `GymsyncTest:testRuleBasedWorkoutGeneration` | unit | PASS | `./test.sh` |
| 4 | Member registration + pass + walk-in upgrade is atomic and blocks duplicate upgrades | `GymsyncTest:testAtomicRegistrationAndWalkInUpgrade` | integration | PASS | `./test.sh` |
| 5 | `getWalkIns()` and `getMemberCheckIns()` return newest date and ID first | `GymsyncTest:testNewestFirstSorting` | integration | PASS | `./test.sh` |
| 6 | Overlapping machine workouts auto-rotate without time overlap and release on checkout | `GymsyncTest:testConflictFreeStationReservation` | integration | PASS | `./test.sh` |
| 7 | New/updated passwords use unique salted `pbkdf2$` hashes and legacy SHA-256 upgrades on login | `GymsyncTest:testPasswordsUseUniqueSaltedPbkdf2AndUpgradeLegacySha256` | unit | PASS | `./test.sh` |
| 8 | `/api/health` is public (`200`) and unauthenticated `/api/members` returns `401` | `GymsyncTest:testPublicHealthAndUnauthenticatedGuard` | integration | PASS | `./test.sh` |
| 9 | `HttpOnly` session cookies work and Staff vs. Admin RBAC + `404` delete guards hold | `GymsyncTest:testStaffVsAdminRbac` | integration | PASS | `./test.sh` |
| 10 | JSON brackets/tabs round-trip intact and CSV neutralizes leading `=` formulas | `GymsyncTest:testJsonEscapingAndCsvFormulaSafety` | integration | PASS | `./test.sh` |
| 11 | Rotating an operator password via `PUT /api/staff/{id}` revokes old sessions immediately (`401`) | `GymsyncTest:testPasswordRotationRevokesOperatorSessions` | integration | PASS | `./test.sh` |
| 12 | Local disk persistence (`gymsync.dat`) preserves users, passes, walk-ins, plans, and check-ins across restarts | `GymsyncTest:testLocalDiskPersistenceAcrossRestarts` | integration | PASS | `./test.sh` |
| 13 | API and static responses include `X-Content-Type-Options`, `X-Frame-Options`, `Referrer-Policy`, and `Cache-Control: no-store` | `GymsyncTest:testSecurityHeadersAndGeneric500` | integration | PASS | `./test.sh` |
| 14 | Cross-port/null `Origin` and `Sec-Fetch-Site: cross-site` mutations are blocked (`403`) | `GymsyncTest:testCrossOriginCsrfBlockedOnMutatingEndpoints` | integration | PASS | `./test.sh` |
| 15 | 5 failed logins for the same IP + username lock out with `429` + `Retry-After` without blocking other accounts | `GymsyncTest:testLoginRateLimitingLockout` | integration | PASS | `./test.sh` |
| 16 | Idle sessions expire (`401`) after configured idle timeout (`gymsync.session.idle.ms`) | `GymsyncTest:testSessionIdleExpiration` | integration | PASS | `./test.sh` |

## 4. Coverage & Known Gaps
- **Java test runner**: Zero-dependency JDK assertions (`./test.sh`); no JaCoCo coverage report is configured.
- **Database persistence tests**: `GymsyncTest` verifies local disk persistence (`gymsync.dat`) across `DataRepository` restarts; live MySQL/SQLite JDBC integration tests remain deferred until a JDBC driver JAR is bundled in `lib/`.
- **Frontend unit/E2E tests**: `node`/`npm` is not installed in this environment, so React Vitest/Playwright tests and `frontend/dist/` rebuilds are deferred to an environment with Node.js (or `.github/workflows/release.yml`).
