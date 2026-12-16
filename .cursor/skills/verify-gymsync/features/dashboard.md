# Dashboard lookup and renewal

Front-desk staff can check attendance and renew a pass directly from member search.

## Sub-features

- Verify today’s check-in count and current occupancy.
- Find a member by username, cancel a renewal and confirm it on a second attempt.

## How to get to it (user POV)

Choose Dashboard in the sidebar. Search for `qa_river` in the renewal queue and choose Renew beside River Vega.

## Driving it with Playwright

Run `.cursor/skills/verify-gymsync/verify.mjs` from the repository root. The steps follow the workout check.

1. Expect one member check-in and one member on the floor.
2. In the dashboard search box, enter `qa_river`. Open Renew and record the proposed dates in 07.
3. Press Escape. Require focus on River’s Renew button and exactly the same two saved membership cycles.
4. Open Renew again and choose Renew pass. In 08, match River’s new end date to the preview. Check that SQLite added exactly one Student cycle for ₱850 with the proposed dates and preserved the previous two cycles.

## Gotchas

This path requires the earlier registration, drawer renewal and open visit. An empty queue is expected for an active pass with more than seven days left. Search all members to find River. The Vite fixture page simulates callbacks and cannot prove a saved renewal.
