# Exercise demonstrations

Members can follow a movement guide while reading the form notes.

## Sub-features

- Play, pause and expand a demo.
- Keep the instructions available when the animation fails.

## How to get to it (user POV)

Open Workouts Hub after check-in. View the selected exercise in Workout Coach, then choose Exercise Library and Push-Up.

## Driving it with Playwright

Run `npm --prefix tests/browser test` from the repository root. Wait for the coach demo, open Push-Up, press Play, Pause and Expand demonstration, then Escape. Check the paused preview and muscle map in 09. The runner blocks the air squat GIF and selects Bodyweight Air Squat. Require both Demo unavailable and Form notes.

## Gotchas

Reduced motion starts the preview paused. Only the missing GIF is simulated. Run `npm --prefix frontend test` to check the media catalog against the Java seeds and inspect GIF frames.
