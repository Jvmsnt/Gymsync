# Member registration

An operator issues a month of access to a new member.

## Sub-features

- members-01 — Create a profile and check the first paid cycle.
- members-02 — Edit the profile without issuing another cycle.

## How to get to it (user POV)

Open Members → Register Member from the directory. Select the saved row and choose Edit Profile.

## Driving it with Playwright

Preconditions: Use the empty roster and student pricing case.

- Run `.cursor/skills/verify-gymsync/verify.mjs` from the checkout root.
- Enter River Vega with username qa_river and the required contact details. Click Activate Pass · ₱850. Expect one River Vega row in capture 02 and a first Student cycle of ₱850 in sqlite.json.

- Set the address to 12 Example Street (02a) and save. Check the drawer (03) and the SQLite user row for the new address. The member must still have exactly one cycle.

## Gotchas

A previous registration would invalidate the test. Relaunch with fresh data for every retry.
