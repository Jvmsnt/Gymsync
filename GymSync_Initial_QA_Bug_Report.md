# GymSync – Initial QA Bug Report

**Project:** GymSync: Gym Membership Management System and Workout Planner  
**Role:** QA Tester & Analyst  
**Prepared by:** Broderick Jr. M. Texon  
**Report type:** Initial manual QA observations  
**Status:** For developer review and retesting

---

## 1. Purpose

This document records the issues observed while manually testing the GymSync application. It is intended to help the development team reproduce, investigate, fix, and retest the reported issues.

The findings below are based on the tester's observations. They identify visible symptoms only; they do **not** confirm the technical root cause.

## 2. Testing Notes

- **Testing method:** Manual functional and usability testing
- **Application version/build:** Not provided
- **Operating system/device:** Not provided
- **Test date:** Not recorded
- **Test account/role:** Not recorded
- **Evidence:** Screenshots, screen recordings, logs, and exact test data should be attached when available. Do not include real passwords or private member information.

Severity and priority suggestions are preliminary. The development team should confirm them after reproducing each issue.

---

## 3. Reported Bugs and Issues

### QA-001 — Data changes are not retained after navigating back

**Category:** Data persistence  
**Suggested severity:** High  
**Status:** Reported; needs reproduction

**Observed result:** After changing or entering data, navigating back causes the application to show the previous data/state. The new information does not appear to be retained.

**Expected result:** When a valid change is saved successfully, the updated information should remain available when the user navigates to another screen and returns.

**Reproduction notes (based on tester observation):**
1. Open a screen where information can be added or changed.
2. Enter or update information.
3. Use the application's Back navigation.
4. Return to the relevant screen and check whether the change remains.

**Developer follow-up:** Check whether the save operation is actually completed, whether the active storage mode is persistent, and whether the screen reloads the latest records. Do not assume the database is the cause until logs and storage configuration are checked.

---

### QA-002 — No visible Logout option

**Category:** Usability / Session management  
**Suggested severity:** Medium  
**Status:** Reported; needs requirements confirmation

**Observed result:** The tester could not find a Logout option in the application interface.

**Expected result:** If user logout is part of the approved requirements, an authorized user should be able to end the current session through a clearly visible Logout option.

**Reproduction notes (based on tester observation):**
1. Sign in to the application.
2. Inspect the available navigation, menu, and account controls.
3. Check whether a Logout option is available.

**Developer follow-up:** Confirm the intended session-management design and approved requirements. If logout is supported, make the control easy to locate and verify that it returns the user to the sign-in screen and ends the active session.

---

### QA-003 — Membership renewal appears successful but the update disappears after navigation

**Category:** Membership / Data persistence  
**Suggested severity:** High  
**Status:** Reported; needs reproduction

**Observed result:** The membership renewal process appears to complete successfully. However, after returning to the Home screen or leaving the current screen, the renewed information is no longer retained. The tester also reported that the update was not retained after logging out or restarting the application.

**Expected result:** After a successful renewal, the member's membership dates and status should remain updated when navigating to Home, reopening the member record, and restarting the application.

**Reproduction notes (based on tester observation):**
1. Open an existing member record.
2. Perform a membership renewal.
3. Check the displayed renewal information.
4. Navigate to the Home screen and reopen the member record.
5. If applicable, sign out or restart the application, then check the record again.

**Developer follow-up:** Verify the renewal transaction result, database write/commit, active storage mode, and the data-loading process after navigation. Check whether the success message is displayed before persistence is confirmed.

---

### QA-004 — Left sidebar cannot be scrolled to view lower information

**Category:** User interface / Usability  
**Suggested severity:** Medium  
**Status:** Reported; needs reproduction

**Observed result:** The left sidebar does not appear to scroll, so information or navigation items near the bottom cannot be viewed.

**Expected result:** The sidebar should allow the user to access all available items, including content below the visible area.

**Reproduction notes (based on tester observation):**
1. Open the main application screen.
2. Look at the left sidebar.
3. Attempt to scroll within the sidebar to view the lower items.

**Developer follow-up:** Check the sidebar's layout, container height, and scroll settings. Confirm that all navigation items remain accessible at the supported window sizes and display resolutions.

---

### QA-005 — Newly added member does not appear in the member records

**Category:** Member registration / Data persistence  
**Suggested severity:** High  
**Status:** Reported; needs reproduction

**Observed result:** After attempting to add a member, the application displays a success message, but the newly added member does not appear in the member records.

**Expected result:** When member registration succeeds, the new member should be saved and appear in the member list or search results.

**Reproduction notes (based on tester observation):**
1. Open the Add Member screen.
2. Enter valid member information.
3. Submit the form.
4. Observe the success message.
5. Check the member records or search for the newly added member.

**Developer follow-up:** Verify input validation, the insert operation, database commit, and whether the member list refreshes after a successful save. Confirm whether the success message reflects a completed save rather than only a submitted form.

---

### QA-006 — Incorrect-password feedback is not noticeable

**Category:** Login / Usability  
**Suggested severity:** Low to Medium  
**Status:** Reported; needs reproduction

**Observed result:** When an incorrect password is entered during login, the feedback message is not noticeable to the tester.

**Expected result:** The application should clearly inform the user that the login attempt was unsuccessful, using a visible and understandable message without revealing sensitive authentication details.

**Reproduction notes (based on tester observation):**
1. Open the login screen.
2. Enter a valid username and an incorrect password.
3. Submit the login form.
4. Observe whether an error message is displayed clearly.

**Developer follow-up:** Check the visibility, placement, contrast, and duration of the login error feedback. Ensure the message is understandable and does not expose confidential information.

---

## 4. Summary of Findings

| ID | Issue | Area | Suggested severity |
|---|---|---|---|
| QA-001 | Data changes are not retained after navigating back | Data persistence | High |
| QA-002 | No visible Logout option | Usability / Session management | Medium |
| QA-003 | Membership renewal update disappears after navigation or restart | Membership / Data persistence | High |
| QA-004 | Left sidebar cannot be scrolled | User interface | Medium |
| QA-005 | Added member does not appear in member records | Member registration / Data persistence | High |
| QA-006 | Incorrect-password feedback is not noticeable | Login / Usability | Low to Medium |

## 5. Recommended Retesting

After the development team makes changes, the QA tester should:

1. Repeat the same steps for each reported issue.
2. Verify that saved member and renewal data remain available after navigation and application restart.
3. Confirm that the member list refreshes after adding a member.
4. Verify the Logout behavior against the approved requirements.
5. Check sidebar scrolling at the supported window sizes.
6. Confirm that incorrect-password feedback is clearly visible.
7. Record each result as **Pass**, **Fail**, or **Blocked**, with screenshots or logs where appropriate.

## 6. QA Conclusion

These six observations are submitted as initial QA findings for the GymSync development team to review. The most important items to investigate first are the data-persistence symptoms involving general changes, membership renewal, and member registration.

The reported success messages should be checked against the actual saved records. A message shown by the interface does not, by itself, prove that information was permanently stored.

Each issue must be reproduced and retested before it can be marked as fixed. The findings in this document are additional observations from the current manual testing and should not be treated as a replacement for the test results already documented in the case study.

---

**Prepared by:**  
Broderick Jr. M. Texon  
QA Tester & Analyst  
GymSync Project
