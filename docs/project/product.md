# Product specification

**Agreed direction · 12 December 2026** · [What runs today](architecture.md#what-runs-today) · [Delivery order](../../PLAN.md)

3 Things is a personal planner for people who find it hard to start or return to a task. Anyone can use it. A person should be able to open the app after a hard week, pick one useful thing and start immediately. Three is the maximum. One is enough.

## Daily planning

1. **Open Today.** A new install opens an empty board. Skip account creation and explain each action when it becomes useful. Keep the [three-zone phone layout](../../design/DESIGN.md#android-today-decision-log). No extra cards, queue preview or statistics on Today.
2. **Capture in one Inbox.** A title is enough. Notes and subtasks are optional. Quick add, paste, shares and assistant captures all use the same Inbox. A person can also choose an empty slot directly.
3. **Choose a day and slot.** A planned day says when to work on a task. A separate optional deadline says when it is due. Moving work to Friday leaves a Monday deadline intact.
4. **Protect the plan.** If the day is full, save a new request to Inbox once. Ask which priority to replace. Cancel keeps all three slots intact. An existing Inbox item stays there without a duplicate. Return displaced open work to Inbox and keep completed work in History.
5. **Show progress against the chosen work.** Keep all three physical rows. Completing the only selected task shows `1 / 1 DONE`. Completing one of two shows `1 / 2 DONE`. The development build shows `0 PLANNED` on an empty day. It uses one tick per occupied row and updates the total after clearing a slot. The signed v1.0.12 release still counts out of three.
6. **Keep the result.** A completed priority stays visible on its day until cleared or replaced. Clearing frees the slot and keeps the completion in History. Undo must restore a consistent board and count.
7. **Welcome people back.** Automatically return unfinished priorities from every past day to Inbox once. Keep their details and deadlines. Leave completed work, today and future dates alone. Open directly on Today without a review step.

**Example.** On Friday, Sam finishes one task and leaves another open. Sam has already planned one task for Monday. On Monday, Friday’s open task is in Inbox, Friday’s completion is still on Friday and Monday has one priority. Opening the app again changes nothing.

## Capture and recall

| Entry point | Expected result |
| --- | --- |
| Paste several lines | Review the titles, skip blanks, edit or cancel before saving. A repeated submission must not duplicate the batch. |
| Android Share → 3 Things | Show an editable title with the original text or link attached. Save once to Inbox. Cancel saves nothing. |
| Inbox task → Plan | Fill the first open slot on the selected day. If all three slots are full, ask which priority to replace. |
| Inbox task → Delete task | Open the title to delete from details, or swipe the row left. Offer **Undo** for either action. |
| Inbox → Menu → History | Search completions grouped by local date. Show a weekly summary and activity over the last seven days. |
| Inbox → Menu → Reminders | Choose the time, snooze or turn it off. A denied permission leaves all planning actions available. |

One completed priority makes a day active. Finishing three on the same day still counts as one active day. A quiet day simply moves through the seven-day window. Keep this feedback in History. There is no streak to lose.

## Help with starting

The development build and pilot keep Today’s three zones unchanged. Tapping a priority shows its saved details. An unfinished priority offers **Help me start** even when it already has steps. A completed priority shows **Clear completed**.

- **Help me start** opens a draft with one new suggestion. For “Book a dentist appointment”, try “Find the dentist’s phone number.” Skip saved steps and let the person write their own when there are no new ideas.
- **Show more steps** reveals the remaining suggestions for the same priority in that editor. Preserve edits and checkmarks. Save only on approval. Cancel leaves the task unchanged.
- **More options** holds **Add steps** or **Edit steps**, deadline controls and actions to move or reorder a priority.

Keep the task list, **+** and **Help me choose** directly in the single Inbox. **Help me choose** suggests up to three tasks for open slots. Only the person can approve the plan. **Menu** groups **History**, **Reminders**, **On-device models** and the [ChatGPT connection](phone-assistant.md). Keep the theme switch on Today only.

The development build includes a free [English title matcher](offline-models.md) and editable suggestions. It works offline without signing in. People can download a larger model and switch back to the starter at any time. Help me choose follows a visible ordering rule based on deadlines and task age.

Manual planning always works. Ask before using any external assistant or enabling local personalization. See the [device and model checks](architecture.md#on-device-ai).

## Optional connections

These are goals for the wider service. The [phone pilot](phone-assistant.md) only shares selected details and receives step suggestions. It cannot create or change a task remotely.

| Connection | User promise |
| --- | --- |
| Sync | Sign in with Google or a six-digit email code. Bring existing work along. Keep editing offline. Ask about conflicting changes. |
| Assistant | Sign in and choose **Allow**. Default access covers reading basic task fields and adding to Inbox. Show the result of a write. Ask before changing or deleting existing work. Notes and subtasks require explicit access. Manage or revoke each connection on phone or web. |
| Google Calendar | Opt in to availability-aware suggestions. Choose and confirm a time block yourself. Denying or removing access leaves tasks usable. |
| Web | Offer the same planning features in a centered board with a collapsible Inbox and keyboard shortcuts. Keep private lists separate across people. |
| Data controls | Import and export JSON and CSV for free. Allow account and cloud data deletion while retaining an offline copy on the device. Explain the effect before deletion. |

Qualify ChatGPT first, then Claude and a named Gemini client. See [assistant access](architecture.md#assistant-access) for the difference between the prototype and the planned service.

## Pilot and scope

Start with the [Android owner trial](private-pilot.md), then invite 5–10 private testers. Observe whether each person can capture a task, start one priority, return after missed days, find a completion and try offline help. Ask what got in the way. Use sample tasks for demonstrations.

The beta is free. Keep offline planning and local AI free. Paid sync or advanced integrations can follow beta. Exclude ads, data sales, fees to retrieve personal data and pressure to maintain activity. Web follows Android. Revisit iOS after the core experience works on both.

[Reasons and open questions](../decisions/index.md) · [Docs hub](../index.md)
