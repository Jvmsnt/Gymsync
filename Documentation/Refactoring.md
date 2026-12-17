# GymSync refactoring report

The baseline is commit `288226d`, the revision printed in the original Appendix B. Both the Swing and web interfaces remain available. The database still has eight tables. No conversion of existing records is required.

| Measure | Baseline | Revised | Change |
| --- | ---: | ---: | ---: |
| Java production lines | 8,480 | 8,113 | −367 |
| Frontend source, CSS and exercise data | 7,242 | 6,943 | −299 |
| Combined production lines | 15,722 | 15,056 | −666 (4.2%) |
| Nonblank production lines | 14,625 | 13,955 | −670 |
| Standalone MySQL script, counted separately | 239 | 231 | −8 |
| Largest production file | 3,042 | 832 | −2,210 |
| Production files over 1,000 lines | 3 | 0 | −3 |

Counts include every line in `backend/src` and `frontend/src`. The script count includes its final line, which has no trailing newline. Tests, build scripts, generated bundles and external libraries are outside the production comparison. Appendix B also includes tests and build files. Page count depends on wrapping, margins and typography.

The 25–35% target would require removing at least 3,931 production lines. The team retained both clients, all storage modes, exercise data and validation. Splitting a class can improve maintainability while leaving the total line count nearly unchanged. For example, the Swing entry point fell from 3,042 to 475 lines, but most of its code still exists in the tab and component classes.

## What changed

- **Storage.** Registration and renewal share one membership insert. Initial setup and later edits share user and exercise inserts. JdbcWrites handles bound parameters and transaction rollback. DataRepository fell from 1,007 to 813 lines.
- **Checkout.** Previously, checkout could commit a departure while leaving stations reserved. The two updates now commit together. The SQLite test forces the second update to fail, checks that the visit stays open, retries and reopens the database.
- **Web API.** GymsyncServer handles startup, sessions and request security. DeskRoutes validates operations and builds drafts before saving them. HttpJson handles body limits and responses. The administrator check uses the role that would actually be saved, including when the request omits the role.
- **Swing.** FrontDeskTabs, AdminTabs and WorkoutTabs build the role-specific screens. SwingUi shares controls, palette and badge painting. The expiring filter uses the same member IDs as its count instead of parsing display text.
- **React.** Registration, walk-in upgrades and edits share a single form state. Shared field markup ties labels to inputs. Unused controls and an unused tooltip provider were removed.

## Verification and limits

The Java suite passed 23 checks, including Swing tab construction and refresh in both themes. The SQLite rollback, retry and restart checks passed. Frontend lint, four test files and the production build passed. Chromium completed the disposable SQLite journey, including registration, a saved profile edit without an extra pass, renewals, check-in, workout reservations and exercise demos. The tests did not exercise a live MySQL server or a full interactive Swing session.

To repeat the counts, run this from the project root with Python 3.

```sh
python3 - <<'PY'
import subprocess

def git(*args):
    return subprocess.check_output(['git', *args])

for revision in ['288226d', 'HEAD']:
    for folder in ['backend/src', 'frontend/src', 'gymsync_database_schema_and_seed.sql']:
        paths = git('ls-tree', '-r', '--name-only', revision, folder).decode().splitlines()
        files = [git('show', f'{revision}:{path}').decode().splitlines() for path in paths]
        print(revision, folder, sum(map(len, files)), sum(bool(line.strip()) for file in files for line in file),
              max(map(len, files)))
PY
```

See [Development](Development.md) for the automated checks and the [browser feature map](../.cursor/skills/verify-gymsync/features/README.md) for the tested journeys.
