# Student pricing

A discount changes the price shown before activating a pass.

## Sub-features

- pricing-01 — Compare Regular and Student prices and supply student proof.

## How to get to it (user POV)

Sign in and open Members → Register Member.

## Driving it with Playwright

Preconditions: The new member form is open with Regular selected.

- Run `.cursor/skills/verify-gymsync/verify.mjs` from the checkout root.
- Select Student under Membership Rate Tier. Enter 2026-00418-IC-0 in Student ID Number. Expect Activate Pass to change from ₱1000 to ₱850 in capture 01.

## Gotchas

This checks monthly pricing. Walk-in fees and other discounts need their own cases.
