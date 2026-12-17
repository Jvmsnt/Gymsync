# GymSync web verification map

Run `npm --prefix tests/browser test` after [setup](../../../Documentation/Development.md#browser-tests). Each run starts with an empty roster, one administrator and seeded exercises. The seven checks share one synthetic student and run in order.

| Check | Evidence |
| --- | --- |
| [Pricing](pricing.md) | 01 student price |
| [Member registration](members.md) | 02 directory row, 02a profile edit, 03 saved address |
| [Renewal](renewals.md) | 03 preview and 04 history |
| [Check-in](check-in.md) | 05 scanner and 06 open visit |
| [Workout planning](workouts.md) | 06 exercises and station assignments |
| [Dashboard](dashboard.md) | 07 confirmation and 08 renewed pass |
| [Exercise demonstrations](demos.md) | 09 paused exercise and muscle map |

Compare screenshots and accessibility snapshots with sqlite.json. Report a missing precondition as a failure with the last successful step. Only claim the entry points exercised here. Quick actions, walk-in upgrades, expiry alerts and custom workout editing need independent runs.
