# 3 Things roadmap

**12 December 2026 · After Pilot 1.2** · [Next change](#next-change) · [Follow-up work](#follow-up-work) · [Device and hosting checks](#device-and-hosting-checks) · [Product rules](docs/project/product.md)

The public baseline is [Android v1.0.12](https://github.com/smrik/App_3Things/releases/tag/v1.0.12). The development branch has an offline planner and a separate **3 Things Pilot** app. Pilot 1.2 passed a [local MCP test](docs/project/phone-assistant.md#local-test-results) using scripted steps. Live ChatGPT pairing and physical phone checks are open.

**Last verified · `e2df7b4` on `work`.** The [Android cleanup](docs/decisions/index.md#after-pilot-12) passed 109 host tests with zero skips, including `PhoneInteropTest`. All 28 connector tests passed and 32 regenerated previews were byte-identical. Debug, instrumentation, unsigned release and pilot APKs built locally. No new release was published.

## Next change

**P1 · Ready to implement locally · Open a pending draft directly.** After asking ChatGPT for help, I want to review the answer without searching through 24 Inbox tasks or remembering which day I picked.

1. Extend [TestPhoneApi](app/src/test/java/com/example/PhoneAssistantTest.kt) to hold more than one proposal. In [PhoneFlowTest](app/src/test/java/com/example/PhoneFlowTest.kt), create two tasks called “Reply to email”, one in Inbox and one planned for tomorrow. Give each a different draft. Reproduce the current dead end in **Inbox → Menu → ChatGPT**, which shows a count but no way to open a draft.
2. In [AssistantDialog](app/src/main/java/com/example/ui/AssistantDialog.kt), make up to three pending drafts selectable by title and location. Show “Inbox” or the planned date and slot. Leave the connected view compact when there are none. Keep Today unchanged.
3. In [MainScreen](app/src/main/java/com/example/ui/MainScreen.kt), use the draft ID and the task snapshot from [PhoneState](app/src/main/java/com/example/assistant/PhoneAssistant.kt). Reuse [ReviewSteps](app/src/main/java/com/example/ui/ReviewSteps.kt) and the existing save and discard paths. Never look up a task by title. Keep the current day selected.

**Done when** either draft opens in one tap from the connection dialog. Back keeps it pending. Discard removes only that draft. Saving an edit appends once, preserves notes and checked steps, and leaves the other task untouched. A moved or completed task, a replaced draft or a disconnected session cannot accept a stale save. Verify both themes at 320 dp. No server, schema change or new MCP permission is needed.

After [Android setup](docs/getting-started.md#android), start with this focused check. Run the full [host checks](#development-environment) before marking P1 done.

```sh
./gradlew :app:testDebugUnitTest --tests com.example.PhoneFlowTest --tests com.example.AssistantDialogTest --tests com.example.PhoneAssistantTest
```

## Follow-up work

Proposed order after P1. Each row is a separate change. Use sample data and keep the single Inbox, three slots and phone approval rule.

| ID | Change and starting point | Acceptance check |
| --- | --- | --- |
| P2 | Show when drafts were last refreshed. Check expiry in `connector/three_things/phone.py`, [PhoneApi](app/src/main/java/com/example/assistant/PhoneApi.kt) and [PhoneAssistant](app/src/main/java/com/example/assistant/PhoneAssistant.kt). | Use a fake clock. Go offline with a draft open, pass its original 24-hour expiry and retry. A failed refresh never advances the timestamp or extends the draft. Expired drafts cannot be saved. Manual editing still works. |
| P3 | Make sharing clear before inviting others. [Capture](app/src/main/java/com/example/ui/Capture.kt) can put the first shared line into the title. Explain that titles always travel and allow a title correction before sharing. Keep preselected details exclusive to the owner build. | Share a sample URL, change its title, then connect a tester build with both detail options off. Confirm the URL stays out of both MCP read tools. Check all four permission combinations and changing hosts. |
| P4 | Keep Today current across midnight. Start in [TaskViewModel](app/src/main/java/com/example/ui/TaskViewModel.kt) and [MainScreen](app/src/main/java/com/example/ui/MainScreen.kt). | Resume a warm app after midnight. Follow today if yesterday was selected as Today, preserve an intentionally browsed future day and recover missed work once. An open draft keeps its text and cannot silently land on the wrong day. |
| P5 | Clarify what clearing or moving a completed task does in [task details](app/src/main/java/com/example/ui/TaskDialogs.kt) and [swipes](app/src/main/java/com/example/ui/Priorities.kt). | Finish two tasks. Clearing one should free just its slot and keep both History records. Reopening must be explicit. Test the checkbox, swipe and Undo against [Room](app/src/main/java/com/example/data/TaskDao.kt). |
| P6 | Evaluate first steps with the [offline models](docs/project/offline-models.md) and a live assistant once available. | Compare clearing email, composing one email and a vague task. Record whether the first action was usable, needed editing or invented details. Add anonymized misses to the offline regression tests. Keep manual entry and offline use available. |

## Device and hosting checks

These checks can run as soon as the relevant device or host is available. Record the date, build, environment, observed result and remaining blocker in the linked guide. Keep codes, private tasks and screenshots of personal data out of the log.

| Status | Check | Evidence needed |
| --- | --- | --- |
| Needs an owner phone | [Private Android trial](docs/project/private-pilot.md) | Install the separate pilot, try Share, work offline, cross midnight and restart. Check model speed, TalkBack, large text, reduced motion and reminders under battery restrictions. Resolve data loss, duplicates and unexpected sharing before inviting 5–10 testers. |
| Needs a private HTTPS host and phone | [Live ChatGPT trial](docs/project/phone-assistant.md#connect-a-test-account) | After local tests, use the owner’s chosen host and two sample accounts. Pair through OAuth, ask about the email task, approve one draft and discard another. Check retries, isolation, expiry, offline disconnect and revocation. Record the client and versions. |
| Before a public update | [Signed upgrade](docs/project/workflow.md#ship) | On a spare phone upgrade a populated v1.0.12 install with the same signing identity. Verify tasks, dates, notes, steps, History and offline restart. A separate pilot install cannot prove an upgrade. A push to `main` can publish an APK. |

Before the first non-owner invitation, complete P3 and verify a separate tester build starts with both detail options off. After a successful owner connection, try a single-use invitation and a clear **Allow** screen with one tester. Check they can pair, review and disconnect without developer help. Keep the [full sync and assistant phases](#phase-3--optional-sync) separate from the review-only pilot.

## First pass

[Android v1.0.12](https://github.com/smrik/App_3Things/releases/tag/v1.0.12) has a working offline board. One card holds three rows. The selected day has a solid fill and today has an inset outline. The [archive test](app/src/test/java/com/example/ArchivePriorityTest.kt) covers completing and clearing a priority. The December 11 review covered both themes at 320 dp and 393 dp. See the [Today decision log](design/DESIGN.md#android-today-decision-log).

Use `serve --phone` for the [phone pilot](docs/project/phone-assistant.md). The standard MCP prototype uses a separate task list.

## Missed days

**Implemented in the development build.** Open priorities from every past day return to the one Inbox. No manual rollover prompt is required. The Room v4 upgrade retains those assignments and adds deadlines and local completion dates. See [the data rules](docs/project/architecture.md#offline-changes-first).

Use the [cold launch test](app/src/test/java/com/example/ColdStartRecoveryTest.kt), [Room tests](app/src/test/java/com/example/MissedPrioritiesTest.kt) and [board tests](app/src/test/java/com/example/TonalPlannerTest.kt) to check these cases before a release.

1. Start with two missed days, an existing Inbox task, a completed priority, one task for today and one for tomorrow.
2. Recover each missed open task in one transaction at startup, resume or a local day change. Clear the schedule only. Keep the same IDs, notes, subtasks and creation times.
3. Reopen twice on the same day and browse other dates. Confirm each recovered task appears once, past completions remain visible and today and tomorrow are unchanged.
4. Cross midnight. The previous day’s unfinished priority now returns to Inbox once. Tomorrow’s task stays assigned to its date, which is now today.
5. Test time-zone changes and date keys from different locales. Verify no review prompt or automatic assignment to today. Run the [Android checks](docs/getting-started.md#android).

The development build also checks slot changes in a transaction. The widget and notification follow today while the board displays another date.

## Phase 1 — Offline Android

**Implemented locally.** [Try the new flows](docs/using-3-things.md#in-the-development-build). The tests below run on the host. A signed upgrade and physical device checks remain open.

| Change | Acceptance check |
| --- | --- |
| [Protect the board after recovery](app/src/test/java/com/example/FullBoardTest.kt) | Complete, clear, undo, reorder and replace priorities. Two rapid moves cannot claim the same slot. A fourth task stays in Inbox once. The widget and notification show today while the person browses another day. |
| [Count the chosen work](app/src/test/java/com/example/PriorityProgressTest.kt) | Complete one of one and two of two. Keep all three slots. Review the empty and cleared states before changing the counter. Check long titles, expanded subtasks, large text, both themes, rapid taps and disabled animations. |
| [Preserve data across upgrades](app/src/test/java/com/example/TaskMigrationTest.kt) | Capture v3 and test a migration with real-shaped sample rows before changing the schema. Move a planned day while keeping the deadline. Recover a missed task without losing its deadline. |
| [Capture from anywhere](app/src/test/java/com/example/CaptureTest.kt) | Quick add, paste and Android Share show editable titles and preserve the original link or text. Check blank lines, duplicate delivery, cancellation and multiline input. Keep the day’s choices intact. |
| [Find finished work](app/src/test/java/com/example/HistoryScreenTest.kt) | Search by title, clear a completed slot and verify the dated record remains. Check the weekly summary, late-night completions and the rolling seven days. Three completed priorities on one day count as one active day. |
| [Check optional reminders](app/src/test/java/com/example/ReminderTest.kt) | If enabled, test snooze, opt-out, denied permission, time-zone changes and clearing the last open task. A reminder opens the relevant day. |

## Phase 2 — Local AI and private pilot

**Local implementation ready for device testing.** The app includes Potion 2M, optional Potion 8M, editable first steps and breakdowns, and an Inbox plan for approval. See [measurements and remaining checks](docs/project/offline-models.md). The owner tried the offline suggestions. The email backlog example led to a new offline action and a local test of phone drafts.

- [Test the model and runtime](docs/project/architecture.md#on-device-ai) against the full APK size target, redistribution terms and device limits. Record quality on realistic sample tasks.
- On a fresh offline install, try **Help me start** with and without saved steps. Edit the first idea and tap **Show more steps**. Confirm that the editor keeps the edit and the same task. Cancel the draft and decline a proposed plan. Verify that nothing changes without approval.
- Check that **More options** exposes manual step editing, deadlines and moves. Find **Clear completed** on a finished priority. From **Inbox → Menu**, reach History, Reminders and On-device models. Test **Undo** after both **Delete task** and a left swipe.
- Test optional model download, interruption, switch, removal and upgrade. Keep the starter usable. No silent cloud fallback.
- Use the [device and hosting checks](#device-and-hosting-checks) to decide when to widen the pilot.

## Phase 3 — Optional sync

Choose a managed EU service after checking the [budget and privacy decisions](docs/decisions/index.md#operation-and-cost). Add Google and email sign-in, stable IDs, revision checks and a local queue. Keep account-free use intact.

**Pass when** a populated phone can join an existing account safely. Edit on two devices while one is offline. Reconnect and verify independent edits merge, conflicting values require a choice and another user sees nothing. Round-trip JSON and CSV. Delete the cloud account and reopen the offline copy without uploading it again.

## Phase 4 — Connect assistants

**Early experiment in Pilot 1.2.** Phone mode supports a narrow path before full sync. An opted-in phone shares summaries from Inbox, planned days and History. Saved steps and notes have separate permissions. An assistant can propose up to three steps and the person reviews them on the phone. Local tests use the MCP SDK. Live ChatGPT qualification still needs a dedicated HTTPS host, OAuth pairing and a physical phone.

Use the shared task service and [per-assistant permissions](docs/project/architecture.md#assistant-access). Provide connection controls on phone and web. Start with ChatGPT over authenticated HTTPS. Qualify Claude next, then a specific Gemini client. The old in-app Gemini API has been removed from the development build.

**Pass per client** when a person can sign in, allow access, add a task and see it once on the phone after a retry. Approve an edit, reject a second edit and test a stale revision. Check private fields, full-day handling, two accounts and revoked access. Document supported versions and limitations before advertising the connection.

## Phase 5 — Calendar and web

- Connect Google Calendar by choice. Suggest work from available time. Create one event per confirmed block. Test denial, retry, time-zone change and disconnect.
- Build the full web planner around a centered day with a collapsible Inbox. Check keyboard capture, planning, History, connection controls, export and offline recovery against Android.
- Consider iOS after these flows work consistently.

## Distribution

Keep Android updates small and verify in-place upgrades through Obtainium. A future Google Play internal test must check app identity, signing compatibility, version codes, current target API rules, privacy disclosures, account deletion and the signed app bundle. Test an upgrade with existing tasks, sync and offline use, then verify the Obtainium update path. Decide on a public Play rollout separately.

## Development environment

In the prepared cloud checkout, use the installed Gradle 9.3.1 and cached dependencies. For the focused check above, replace `./gradlew` with `gradle --offline` after activating the tools. Set up [the connector](docs/getting-started.md#connector-prototype) before the full suite so the Android-to-Python test runs.

```bash
cd /workspace/App_3Things
source /workspace/android-dev/activate.sh
gradle --offline :app:verifyRoborazziDebug :app:assembleDebug
```

Check `app/build/test-results/testDebugUnitTest/TEST-com.example.PhoneInteropTest.xml` for one test with zero skips. For a fresh clone, follow [Install and run](docs/getting-started.md). Android device checks run in the [build workflow](.github/workflows/build.yml).
