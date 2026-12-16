# GymSync setup

For the demo and first login, follow the [quick start](../README.md). Run the commands below from the project folder.

## Storage

A fresh installation uses `gymsync.dat` in the working directory. Run only one instance per file. Stop GymSync before making a backup or restoring one.

| To use | Set this environment variable | Equivalent JVM property |
| --- | --- | --- |
| A specific local file | `GYMSYNC_STORE_FILE=/path/to/gymsync.dat` | `gymsync.store.file` |
| SQLite | `GYMSYNC_DB_URL=jdbc:sqlite:gymsync.db` | `gymsync.db.url` |
| MySQL 8.0+ | `GYMSYNC_DB_URL=jdbc:mysql://127.0.0.1:3306/gymsync` | `gymsync.db.url` |
| Sample data for one session | `GYMSYNC_STORE_FILE=memory` | `gymsync.store.file` |

Demo mode takes priority over all database settings. Otherwise, an explicit JDBC URL takes priority over a local file path. With no settings, GymSync opens an existing `gymsync.db` as SQLite. If both default files exist, startup stops until you select one.

**Changing storage settings does not migrate records.** If GymSync cannot open a store, it stops. Check the path, driver, and connection settings before restoring a backup.

### SQLite and MySQL

1. Put the JDBC driver and its dependencies in `lib/` when using the source launchers.
2. Set `GYMSYNC_DB_URL` as shown above. For MySQL, create the database first and set `GYMSYNC_DB_USER` and `GYMSYNC_DB_PASSWORD` in the process environment. The JVM equivalents are `gymsync.db.user` and `gymsync.db.password`.
3. Start GymSync. It creates missing tables. The optional [MySQL script](../gymsync_database_schema_and_seed.sql) also creates indexes and refreshes the reporting view while preserving existing rows.

## Administrator setup

If you close the setup window before saving, restart GymSync and use the new window it opens. Older installations with the original demo admin password also prompt for a replacement. Demo passwords are disabled for saved rosters. Reset the staff password under **Staff & Accounts**.

## Headless server

For a new roster or an admin password replacement, supply `GYMSYNC_INITIAL_ADMIN_PASSWORD` through the process environment for that launch only. Use at least 12 characters with no leading or trailing spaces. Remove the variable after setup.

On macOS or Linux, run the server without opening a browser window.

```sh
./run.sh --headless
```

Open the address printed in the terminal, normally <http://127.0.0.1:8080>. Press Ctrl+C to stop the server.

## Swing desktop

The optional Swing client uses the same storage settings and prompts for the initial password in a desktop dialog. Close the web desk before opening the same local file. On macOS or Linux with JDK 17 or newer, run the following commands.

```sh
mkdir -p build
javac --release 17 -encoding UTF-8 -d build -cp "lib/*" @sources.txt
java -Dfile.encoding=UTF-8 -cp "build:lib/*" gymsyncapp --swing
```
