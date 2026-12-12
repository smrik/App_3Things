# 3 Things roadmap

**Unreleased** · [Recovery and board safety](#missed-days) · [Next change](#next-change) · [Product specification](docs/project/product.md) · [Architecture](docs/project/architecture.md) · [Docs hub](docs/index.md)

Work in small changes with a visible result and a test. The phases give the intended order. A checked release needs its own [verification](docs/project/workflow.md#ship).

## First pass

[Android v1.0.12](https://github.com/smrik/App_3Things/releases/tag/v1.0.12) has a working offline board. One card holds three rows. The selected day has a solid fill and today has an inset outline. The [archive test](app/src/test/java/com/example/ArchivePriorityTest.kt) covers completing and clearing a priority. The December 11 review covered both themes at 320 dp and 393 dp. See the [Today decision log](design/DESIGN.md#android-today-decision-log).

The standard MCP prototype uses its own database. The [private phone pilot](docs/project/phone-assistant.md) tests draft suggestions against the Android board. General sync and public assistant access remain planned work. The development build includes offline task help.

## Missed days

**Implemented in the development build.** Open priorities from every past day return to the one Inbox. No manual rollover prompt is required. The Room v4 upgrade retains those assignments and adds deadlines and local completion dates. See [the data rules](docs/project/architecture.md#offline-changes-first).

Use the [cold launch test](app/src/test/java/com/example/ColdStartRecoveryTest.kt), [Room tests](app/src/test/java/com/example/MissedPrioritiesTest.kt) and [board tests](app/src/test/java/com/example/TonalPlannerTest.kt) to check these cases before a release.

1. Start with two missed days, an existing Inbox task, a completed priority, one task for today and one for tomorrow.
2. Recover each missed open task in one transaction at startup, resume or a local day change. Clear the schedule only. Keep the same IDs, notes, subtasks and creation times.
3. Reopen twice on the same day and browse other dates. Confirm each recovered task appears once, past completions remain visible and today and tomorrow are unchanged.
4. Cross midnight. The previous day’s unfinished priority now returns to Inbox once. Tomorrow’s task stays assigned to its date, which is now today.
5. Test time-zone changes and date keys from different locales. Verify no review prompt or automatic assignment to today. Run the [Android checks](docs/getting-started.md#android).

The development build also checks slot changes in a transaction. The widget and notification follow today while the board displays another date.

## Next change

Run an in-place upgrade from v1.0.12 on a test phone before releasing the offline changes. Check notification delivery under battery restrictions, sharing from another app, large text, TalkBack and reduced motion. Measure offline model performance on real devices, then start the [private pilot](docs/project/product.md#pilot-and-scope).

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
- Run the [owner trial](docs/project/private-pilot.md), then invite 5–10 people. Collect examples of confusing steps before widening access.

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

In the prepared cloud checkout, activate the installed Android tools and run the host checks used by CI.

```bash
cd /workspace/App_3Things
source /workspace/android-dev/activate.sh
./gradlew :app:verifyRoborazziDebug :app:assembleDebug
```

For a fresh clone, follow [Install and run](docs/getting-started.md). Android device checks run in the [build workflow](.github/workflows/build.yml).
