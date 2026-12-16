# Renew an active pass

An operator previews the next month and adds it to a current pass.

## Sub-features

- renewals-01 — Compare the predicted dates and charge with the new cycle.

## How to get to it (user POV)

Choose River Vega in Members and read Next +1 Month Renewal Preview.

## Driving it with Playwright

Preconditions: River has exactly one current Student cycle.

- Run `.cursor/skills/verify-gymsync/verify.mjs` from the checkout root.
- Record the preview in 03. Click Renew +1 Month once. Check Cycle #0002 in 04 and match its saved dates to the preview and its fee to ₱850.

## Gotchas

A second click can buy another month. Start over if the action was ambiguous.
