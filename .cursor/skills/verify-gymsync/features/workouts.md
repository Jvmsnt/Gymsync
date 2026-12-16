# Automatic workout planning

An arriving member sees exercises and the stations to use for the selected split.

## Sub-features

- workouts-01 — Check the generated plan, exercise names and station assignments.

## How to get to it (user POV)

On Member Check-In, view the schedule after reserving stations.

## Driving it with Playwright

Preconditions: The exercise library is populated and River has no custom plan.

- Run `.cursor/skills/verify-gymsync/verify.mjs` from the checkout root.
- Read the schedule in 06. Require every exercise and station to appear on screen. Compare reserved exercise IDs with the saved plan for this visit’s split in sqlite.json.

## Gotchas

Auto selects a split based on the day. Do not hardcode a weekday or an exercise order.
