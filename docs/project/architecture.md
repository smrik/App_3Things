# Technical architecture

Room holds the phone’s tasks. The standard MCP prototype has a separate store. The optional [phone pilot](phone-assistant.md) shares a temporary snapshot for draft suggestions. The proposed service gives the phone, web and approved assistants a shared set of tasks only after the person enables sync.

## What runs today

| Component | Current behavior | Implementation |
| --- | --- | --- |
| Android development build | Compose displays one selected day. The view model observes Room directly. | [MainScreen](../../app/src/main/java/com/example/ui/MainScreen.kt) → [TaskViewModel](../../app/src/main/java/com/example/ui/TaskViewModel.kt) → [TaskDao](../../app/src/main/java/com/example/data/TaskDao.kt) |
| Storage in v1.0.12 | Room v3 uses integer IDs. A task stores title, notes, JSON subtasks, creation and completion times, focus state, slot and planned date. There is no separate deadline. | [Task](../../app/src/main/java/com/example/data/Task.kt) · [AppDatabase](../../app/src/main/java/com/example/data/AppDatabase.kt) |
| Today in v1.0.12 | The counter uses `X / 3`. Inbox offers a manual action for yesterday’s unfinished work. It fills free slots today before sending surplus to Inbox. The widget and notification receive the selected day’s tasks. | [Priority rows](../../app/src/main/java/com/example/ui/Priorities.kt) · [Notifications](../../app/src/main/java/com/example/AppNotifier.kt) |
| Breakdown in v1.0.12 | With an API key, this release could send the title and notes to Google. The development build uses local matching. Android system backup is enabled separately. | [Released Gemini client](https://github.com/smrik/App_3Things/blob/v1.0.12/app/src/main/java/com/example/data/GeminiApi.kt) · [Manifest](../../app/src/main/AndroidManifest.xml) |
| Private phone pilot | A dedicated host can read shared tasks, dates and status, and stage drafts for open tasks. Each new connection needs explicit approval. | [Android client](../../app/src/main/java/com/example/assistant/PhoneAssistant.kt) · `connector/three_things/phone.py` |
| Separate MCP prototype | Python serves desktop clients over stdio or remote clients over Streamable HTTP. SQLite stores tasks per owner. Desktop and hosted profiles are separate. | In a prototype checkout see `connector/three_things/` and `connector/tests/`. |

## Offline changes first

**Development build · Room v4.** At first resume, subsequent resumes and system date or time changes, [the board](../../app/src/main/java/com/example/ui/MainScreen.kt) refreshes the device’s local date. Browsing dates has no effect on recovery. One transaction selects valid past dates from open priorities. For the matching rows it sets `isFocus = false` and clears `focusSlot` and `targetDate`. All other fields stay intact. A second run sees no eligible rows.

The [date helpers](../../app/src/main/java/com/example/data/PlannerDates.kt) generate Gregorian `YYYY-MM-DD` keys. They interpret legacy decimal digits for comparisons and skip malformed dates. They use UTC only to validate calendar dates and add a day. The device time zone determines today.

The widget and notification follow today even while browsing. Room checks assignments inside transactions. Planning and moves use [the same free slots](../../app/src/main/java/com/example/data/PlanSuggestions.kt).

The phone draft lookup and the final Room save use [the same task comparison](../../app/src/main/java/com/example/data/Task.kt). A change to identity, title, assignment, deadline, completion or steps blocks the save. The editor keeps a snapshot without notes and writes only the steps. A draft left open over midnight cannot restore a recovered assignment. A malformed step list stays untouched. If sharing steps is enabled, the phone skips that task and reports the omission.

**Upgrade a populated phone.** [Room](../../app/src/main/java/com/example/data/AppDatabase.kt) exports its schemas and migrates [v3](../../app/schemas/com.example.data.AppDatabase/3.json) to [v4](../../app/schemas/com.example.data.AppDatabase/4.json) without destructive fallback. The [upgrade test](../../app/src/test/java/com/example/TaskMigrationTest.kt) creates a populated v3 file, migrates it and reopens it after changing time zones. Keep the package ID and signing certificate stable for in-place upgrades.

- `deadline` is an optional calendar date. Rescheduling and recovery change the planned day independently.
- `completedDay` records the local date when someone checks off a priority. Older rows have only timestamps, so migration uses the phone’s time zone at upgrade. A completion near midnight in another zone can appear a day earlier or later. [History](../../app/src/main/java/com/example/ui/HistoryModel.kt) groups by the saved date even after travel.
- [Capture](../../app/src/main/java/com/example/ui/Capture.kt) waits for Room to save the reviewed tasks together. Shares preserve the original text in notes. Android saves drafts during activity recreation. To stay within the saved-state buffer, the editable text and pending share queue each have a 65,536 UTF-16 code unit limit. The app rejects an oversized paste or share with a warning and keeps the current draft.
- A replacement checks both assignments inside a transaction. The old row retains its completion or returns to Inbox.
- [Reminders](../../app/src/main/java/com/example/Reminders.kt) are off by default. Android schedules one inexact alarm for the next eligible day. Delivery checks permission and open work again. The receiver reschedules on reboot and local time changes.

The remaining proposals relate to sharing tasks across devices.

| Proposed data | Invariant |
| --- | --- |
| Task | Keep the local key. Assign a stable external ID once, including for existing rows. Keep an optional deadline separate from the planned day. |
| Priority assignment | One task occupies at most one slot. A person has at most one occupant per day and slot, in the range 1–3. Check and write together, including swaps and replacements. |
| Completion | Retain the completion time and local day when the slot clears. Preserve whether it was a priority. Undo must correct the related history and weekly count. |
| Pending change | Commit the local edit and its retry ID together for a synced account. A retry of that change must produce the same result. |

## On-device AI

The development build bundles Potion 2M. [LocalCoach](../../app/src/main/java/com/example/ai/LocalCoach.kt) loads one model on demand. A [Kotlin matcher](../../app/src/main/java/com/example/ai/TaskCoach.kt) uses the priority title to select a set of editable steps. [Help me choose](../../app/src/main/java/com/example/data/PlanSuggestions.kt) orders the Inbox by deadline and creation time. Both paths wait for approval before writing.

The [evaluation record](offline-models.md) covers the optional model, privacy, licensing and test results. The goal remains **under 200 MB for the whole initial APK**. Before distribution, run the following checks.

1. Check redistribution rights for the weights and runtime. Measure the signed APK, installed size, peak memory, response time and battery impact on real phones. Record Android version, device and languages tested.
2. Start a fresh install in airplane mode. Tap **Help me start**, edit the first suggestion and tap **Show more steps**. Check that the extra steps match the same priority and preserve the edit. Review relevance, invented details and whether a person can start immediately. A failure must preserve existing steps and leave manual editing available.
3. Show optional models with download size, required space and compatibility. Download only on request. Stage the file, verify its integrity against trusted metadata, then activate it. Test interruption, low storage and a failed integrity check.
4. Keep a working model during upgrades. Preserve the chosen model across app updates when compatible. Removing the active download returns to the bundled starter. Allow personalization only after opt-in.

Keep inference behind a local interface that returns suggestions for review. An unavailable model must never send a task to a remote provider automatically. If the size and quality targets conflict, bring measurements to the [decision log](../decisions/index.md#local-ai) before changing the promise.

## Proposed sync path

```mermaid
flowchart TD
    Phone["Android planner"] <--> Room["Room and pending edits"]
    Phone --> Model["Local model"]
    Room <-->|When sync is enabled| Service["Authenticated task service"]
    Web["Web planner"] <--> Service
    Assistant["Approved assistant"] <-->|OAuth| MCP["MCP permission checks"]
    MCP <--> Service
    Service <--> Store["EU storage per account"]
```

Use managed EU hosting. Evaluate Supabase against cost, data residency, backup and deletion requirements before selecting a provider. Encrypt traffic and stored data. The service must process authorized task fields, so this design does not provide end-to-end encryption.

- **First connection.** Sign in with Google or a six-digit email code. Preview a merge of local and account data. Match known IDs. Ask about ambiguous duplicates. Two tasks with identical titles may be intentional.
- **Reconnect.** Send queued operations with their retry IDs and last known revisions. Merge independent field changes. Show both versions of conflicting edits, edits against deletions and same-slot claims. Preserve both tasks until the person resolves the conflict.
- **Disconnect.** Stop remote writes, revoke access and isolate queued changes by account. Never replay one person’s changes under a different login. On cloud deletion, retain the requested offline copy and prevent automatic re-upload. Test restore from JSON and CSV.
- **Calendar.** Request only the access needed for availability. Ask separately before event creation. Link a confirmed time block to the task so a retry creates one event. Revocation must leave the task intact.

## Assistant access

The Model Context Protocol (MCP) lets an assistant call task tools. The standard prototype exposes list, add, edit, move and complete or reopen. Hosted access uses one-time invitations and OAuth with PKCE. Its broad grant includes notes and edits. It has no delete tool, per-action approval or phone sync.

Phone mode uses its own HTTPS origin, database, OAuth scope and three tools. The phone exchanges a one-time invitation for its own credential. Private Android storage excluded from backup holds that credential and a separate key. A keyed reference binds each proposal to the task, creation time, title, assignment and prior steps. Saved steps and notes each require an explicit choice on the phone. The tools list task summaries, fetch shared details by reference and propose steps on open tasks. Only the local approval action can append steps. The server discards stale snapshots and drafts, tracks rejected proposals to suppress retries and removes shared data on disconnect. [Check both accounts](phone-assistant.md#check-isolation-and-disconnect) before release.

The planned service must identify the owner and assistant from the authorized session on every call. Keep credentials on the server. Enforce access before reading or writing, and filter tool results, errors and logs. Treat task contents as user data.

| Request | Default behavior for a connected assistant |
| --- | --- |
| Read tasks | Return titles, dates, priority and completion status. Include only the identifiers and revisions required to operate. |
| Read notes or subtasks | Require explicit permission for those fields. Apply the same rule to write responses. |
| Add a task | Accept an explicit request, save once to Inbox and report the result. Retry with the same request ID. |
| Edit, move, complete, reopen or delete | Show the proposed change. Require approval by default. Check permission and revision again before applying it. |
| Fill an occupied day | Keep the new task in Inbox and ask what to replace. Cancel preserves the board. |
| Revoke access | Stop that assistant’s access on phone and web. Reject its next call and token refresh. |

Qualify each client with two test accounts, a revoked connection, a repeated create and an offline phone edit. [Release criteria](../../PLAN.md#phase-4--connect-assistants) · [Docs hub](../index.md)
