# Decision log

**12 December 2026 · Product direction.** These 48 choices describe the intended product. Numbers follow the planning discussion. See [shipped behavior](../project/architecture.md#what-runs-today) and [delivery order](../../PLAN.md) before assuming a feature is available.

## Access and ownership

People should be able to plan in private and connect a service only when it helps. An account requirement would add setup before the first task.

| ID | Choice |
| --- | --- |
| 01 | Build for individual users, starting with the owner as the first tester. |
| 02 | Make offline, account-free use the default. Offer sync separately. |
| 03 | Offer Google sign-in and a six-digit email code. |
| 04 | Configure permissions separately for each assistant. |
| 05 | Let people inspect and revoke connections from the phone and website. |
| 06 | Verify ChatGPT first, then Claude, then a specific Gemini client. |
| 07 | Use an OAuth sign-in and Allow flow without asking people to copy keys. |
| 08 | Default to reading and adding. Changes to existing tasks and deletions require approval by default. Report every write. |
| 09 | Share basic titles, dates, priority and status. Keep notes and subtasks private until explicitly allowed. |
| 10 | When all three slots are occupied, keep a new request in Inbox once and ask which slot to replace. |

Revisit client support when a client changes its consent flow or cannot enforce the [access rules](../project/architecture.md#assistant-access).

**12 December · Pilot 1.2.** The offline matcher returned generic advice for a backlog of email. The pilot now distinguishes that from composing a message. For more context, start in ChatGPT and review the proposal in the original task. [Phone mode](../project/phone-assistant.md) shares titles, plans, deadlines and status after consent. Include Inbox, other days and History so a suggestion can account for the person’s other work. The owner chose to include saved steps and notes, including shared links and text. Both are selected in the private pilot and can be turned off separately before connecting. Leave both unselected in the regular build. The assistant can read shared tasks and propose steps, with changes approved on the phone. Keep Room as the source of truth and preserve manual and offline help. Live ChatGPT testing is still pending.

## A manageable day

One place to capture work removes a sorting decision. A missed day should leave the next day open. Filling today automatically would make a past plan override a new one.

| ID | Choice |
| --- | --- |
| 11 | Keep one Inbox across every capture method. |
| 12 | Keep the planned workday independent of an optional deadline. |
| 13 | Return unfinished priorities from all past days to Inbox once. Preserve deadlines and leave present and future plans intact. |
| 14 | Keep completed priorities on their day until cleared or replaced. Preserve history. |
| 15 | Suggest up to three tasks on request. The person approves the plan. |
| 16 | Allow one to three chosen priorities. Count completed work against the number chosen. |
| 17 | Give one small, concrete first action when someone asks for help starting. |

**12 December · Android implementation.** Keep three slots visible and count only chosen work. The [Today design record](../../design/DESIGN.md#android-today-decision-log) covers the empty label and progress ticks. The [offline data rules](../project/architecture.md#offline-changes-first) preserve deadlines across moves and capture the local completion date. History and optional reminders are available through Inbox, keeping the focus on Today’s three choices.

**12 December · Development build and pilot.** A person may need help resuming a task even after writing steps. Keep **Help me start** available on unfinished priorities. The earlier design asked people to choose how much help they wanted before seeing an example. Show one action first and let **Show more steps** reveal the rest in the same draft. Keep edits and checkmarks intact. **Cancel** discards the draft.

Keep the saved task visible and group manual edits, deadlines and moves under **More options**. Leave **Clear completed** visible on finished priorities. Collect History, Reminders and On-device models in **Inbox → Menu** so the list, capture and planning controls have room. Keep the theme switch on Today. Moving **Delete task** into Inbox task details reduces the chance of tapping it while choosing work. Keep swipe and **Undo**. During the [owner trial](../project/private-pilot.md), watch for missed controls or lost edits before widening the pilot.

## Sync and data control

A person may already have work on both devices. A blind overwrite could erase a more urgent update.

| ID | Choice |
| --- | --- |
| 18 | Merge existing local and cloud data on first connection. Avoid accidental duplicates. |
| 19 | Keep editing offline and queue changes for reconnect. |
| 20 | Merge compatible edits automatically. Ask about conflicting changes. |
| 21 | Encrypt data in transit and at rest. Limit server access by account and permission. Authorized server processing rules out an end-to-end encryption claim. |
| 22 | Support JSON and CSV import and export. Allow deletion of cloud data and the account while keeping local tasks. |

Revisit the trust model if an integration needs more data. Test a conflict, a lost connection and an account switch before enabling sync for testers.

## Capture and feedback

Capture should take a single line. History should help people notice what they did, including during an uneven week.

| ID | Choice |
| --- | --- |
| 23 | Provide a full web planner with the same core capabilities. |
| 24 | Center the day on desktop and let people collapse the Inbox sidebar. |
| 25 | Support quick titles, optional notes, pasted lists, keyboard shortcuts and sharing. |
| 26 | Open an empty Today on first use. Teach actions as needed. |
| 27 | Organize the app around Today, Inbox and History. |
| 28 | Use Google Calendar availability for suggestions only after opt-in. |
| 29 | Let people choose and confirm calendar time blocks. |
| 30 | Let Android Share open an editable title with original text or link, then save to Inbox. |
| 31 | Offer a searchable completion log grouped by date and a weekly summary. |
| 32 | Keep a rolling seven-day activity view in History. Avoid a reset-to-zero streak. |
| 33 | Count a day once when at least one priority is completed. |

Review with testers if tracking starts to feel like pressure or if calendar access is confusing. The [capture checks](../../PLAN.md#phase-1--offline-android) cover cancellation and duplicate delivery.

## Operation and cost

Keep the offline product useful even if a hosted service becomes unavailable. Start with managed infrastructure to limit operating work during beta.

| ID | Choice |
| --- | --- |
| 34 | Prefer a managed EU service. Supabase is a candidate to evaluate. |
| 35 | Aim for €0 during development and at most €20 per month in beta. Verify pricing before committing to a service. Any spending requires a separate decision. |
| 36 | Connect existing assistants through MCP. Keep built-in help usable locally. |
| 37 | Aim to open-source the Android app and connector. Operate hosted services separately. Choose a license and verify third-party rights before granting redistribution rights. |
| 38 | Offer a free beta. Keep offline use and data export free. Consider paid cloud sync or advanced integrations later. Exclude ads, data sales and manipulative engagement. |

The repository is public. At the baseline commit it has no declared project license. Revisit provider and licensing choices before distributing third-party models or inviting hosted users.

## Local AI

A person should be able to try help on a first launch without a connection. A large mandatory download would delay that first use.

| ID | Choice |
| --- | --- |
| 39 | Keep on-device AI free. |
| 40 | Bundle a small starter in the first release with on-device AI. Offer optional better models with simple download, switch and remove actions. |
| 41 | Preserve manual planning. Use an external assistant only by explicit choice. |
| 42 | Make local personalization opt-in. |
| 43 | Put help beside relevant tasks and choices. Keep a general chat screen out of the planner. |
| 44 | Target an initial APK under 200 MB including the model and runtime. |

**12 December · Development build.** Bundle Potion 2M and offer Potion 8M on request. The small generative candidate produced unrelated actions on ordinary tasks. The selected models match a title to editable steps, which limits the scope of suggestions. [Compare the measurements](../project/offline-models.md) before the pilot. Keep the larger download optional. The model never learns from a person’s history.

## Rollout

| ID | Choice |
| --- | --- |
| 45 | Build Android first, web next and consider iOS later. |
| 46 | Deliver small, verified Android updates through Obtainium. |
| 47 | Start with the owner, then invite 5–10 private testers. |
| 48 | Prioritize offline reliability, capture, history and local AI. Follow with sync, assistant access, calendar and web. |

**12 December · Owner trial.** Give [3 Things Pilot](../project/private-pilot.md) its own Android app ID and local test signature so the owner can keep the signed planner and its tasks. Disable Android cloud backup for the trial. A signed upgrade still needs a separate check.

A small pilot lets us spot lost tasks or confusing recovery before more people depend on the app. Use the [pilot plan](../project/product.md#pilot-and-scope) to review results before expanding.

## After Pilot 1.2

**12 December 2026 · Development branch.** Room handles the local task transactions. The removed repository only forwarded calls. The view model now uses the DAO directly. Slot selection, step decoding and draft comparisons each have one implementation. Keep the final comparison in the Room transaction even when the editor has already checked a draft. Revisit a separate data layer when sync needs to coordinate local and remote changes.

**Proposed next feature.** The [next change](../../PLAN.md#next-change) lets the owner open a draft from the existing ChatGPT dialog. A count alone still leaves someone searching a long Inbox or browsing other days. Try title and location there first. Keep Today quiet and preserve phone approval. Reconsider the entry point if the owner still cannot find a proposal. Live ChatGPT pairing and a signed upgrade each need [separate evidence](../../PLAN.md#device-and-hosting-checks).

## Research behind the choices

- [Task management for adults with ADHD](https://arxiv.org/abs/2603.17258) reports 22 interviews and a separate concept study with 20 participants. It informed the focus on returning after missed days and requesting help. Those design choices still need testing.
- [Trial of SMS reminders](https://doi.org/10.3389/fdgth.2022.821031) found no overall improvement in module completion in a self-guided intervention. Keep reminders optional and evaluate their usefulness here.
- [Meta-analysis of progress monitoring](https://doi.org/10.1037/bul0000025) provides broader context for showing progress. The three-slot limit and seven-day window are product decisions. These studies do not establish clinical benefits for 3 Things.

[Docs hub](../index.md) · [Earlier Android design decisions](../../design/DESIGN.md#android-today-decision-log)
