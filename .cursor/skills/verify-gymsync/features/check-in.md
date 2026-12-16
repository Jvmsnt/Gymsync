# Member arrival

A member checks in by username and gets a workout schedule.

## Sub-features

- check-in-01 — Find an active pass and open a single visit.

## How to get to it (user POV)

Navigate to Member Check-In in the sidebar.

## Driving it with Playwright

Preconditions: River has a current pass and no open visit.

- Run `.cursor/skills/verify-gymsync/verify.mjs` from the checkout root.
- Enter @qa_river in Scan Pass, leave Auto Split Day selected and capture 05. Click Check In & Reserve Stations. Expect a workout in 06 and one open visit for River in SQLite.

## Gotchas

Use the sidebar to avoid the similarly named overview shortcut. A missing active pass should stop the run.
