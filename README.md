# GymSync

GymSync helps gym staff register members, renew passes, check people in, and plan workouts.

![GymSync demo dashboard showing check-ins, walk-ins, and passes due for renewal](Documentation/dashboard.png)

## Try the demo

The demo opens with sample members and visits. **Changes disappear when you exit.**

Install **JDK 17 or newer**, then clone or download this repository and open the project folder in a terminal. The web app is already built.

**Windows (Command Prompt)**

```bat
set GYMSYNC_STORE_FILE=memory
run.bat
```

**macOS and Linux**

```sh
GYMSYNC_STORE_FILE=memory ./run.sh
```

Choose **Admin Desk** on the sign-in screen. Try **Renew** next to a member in the renewal queue, or open **Workouts Hub → Exercise Library** to watch an exercise demonstration.

## Start your own desk

If you tried the demo, exit it first. On Windows, also close the Command Prompt where you set demo mode.

- **Windows** — Double-click `run.bat` in the project folder. If you prefer a copy with Java included, download the Windows ZIP from [Releases](https://github.com/Jvmsnt/Gymsync/releases), extract it, and open `GymSync.exe`.
- **macOS and Linux** — Run `./run.sh` from the project folder.

In the window GymSync opens, enter and confirm an admin password of at least 12 characters with no spaces at either end. Choose **Save & Open Desk Console**. Next time, sign in as `admin` with that password.

A fresh installation saves your roster in `gymsync.dat` in the working directory. **Back up this file before upgrading.** If you already have a `gymsync.db` file, check the [storage settings](Documentation/Setup.md#storage) before starting.

## Guides

- [Setup and storage](Documentation/Setup.md) — SQLite, MySQL, headless startup, and the Swing desktop.
- [Development and testing](Documentation/Development.md) — Java server, React frontend, and release builds.
- [Exercise guide and media credits](Documentation/ExerciseDemos.md) — Offline playback and reuse restrictions, including the noncommercial rowing clip.
