# GymSync contribution workflow

## Start each independent task

- Fetch the latest `origin/main` and create a fresh `jvmsnt/<short-task-name>` branch from it before editing. Keep follow-up fixes for the same task on its existing branch and PR.
- Preserve unrelated changes. Stage only the files for this task. Never commit or push directly to `main`.

## Verify before opening a PR

- Run checks relevant to the change. Use `./test.sh` for Java, and `npm --prefix frontend run lint`, `npm --prefix frontend test` and `npm --prefix frontend run build` for frontend changes. Include regenerated `frontend/dist` files when the build changes them.
- For web desk behavior, follow [verify-gymsync](.cursor/skills/verify-gymsync/SKILL.md). Exercise the affected user path and verify the resulting state. Extend the feature map and checks when a workflow changes.
- Use disposable data. Keep credentials, databases and raw verification artifacts out of Git. Report failures and any checks you could not run.

## Publish for review

- Push the task branch and open one draft pull request against `main` for each independent task.
- Summarize the change, list verification and results, and include screenshots with synthetic data for UI changes. Share the PR link with the user.
- Leave merging to the user.
