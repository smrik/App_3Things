# Using 3 Things

Start with one task. You can choose up to three priorities per day and keep everything else in one Inbox.

The main guide covers Android v1.0.12. [See what changes in the development build](#in-the-development-build). [Install or update with Obtainium](../README.md#install-or-update-with-obtainium).

## Save a task for later

1. On **Today**, tap **+** at the bottom right.
2. Enter a title, such as “Call the dentist”. Add notes if you like.
3. Tap **Add task**. Tap **INBOX** to see the task, then **PRIORITIES** to return.

## Choose a priority

1. Tap a date in the top row. Swipe across the dates to change weeks. A solid fill marks the selected day. A thin outline marks today.
2. Tap **Choose from inbox** in the slot you want.
3. Tap a task to fill that slot. If the Inbox is empty, enter a title and tap **Add task**.

When viewing another day’s priorities, tap the **Today** heading to jump back.

## Finish a task

1. Tap the checkbox or swipe the priority right. The title gets a line through it. Tap the checkbox again to reopen it.
2. Leave finished tasks visible as long as you like. To free up space, tap a finished title and choose **Clear completed**.

**Clear completed** clears **all finished priorities on the selected day**. The app keeps the completion records. This version has no History screen or undo for clearing.

## Fix a mistake

- **Wrong day or slot** — Swipe the priority left to return it to Inbox, then choose it again. This also reopens a finished task.
- **Unwanted Inbox task** — Tap **×** beside the task or swipe it left to delete it. Tap **Undo** immediately if you deleted it by mistake.

## Pick up yesterday’s work

1. Tap **INBOX**. Look for **Unfinished from yesterday**.
2. Tap **Roll over** to fill today’s free slots and send the rest to Inbox. Tap **×** to leave yesterday’s tasks in place.

This version checks only yesterday at startup. For an earlier day, select its date if it’s still visible and move unfinished priorities to Inbox yourself. [The development build](../PLAN.md#missed-days) does this automatically for every past day. It leaves today’s slots open for your choices.

## In the development build

These features are available in the local Android build. The signed v1.0.12 release still works as described above.

- **Choose one thing.** An empty day reads `0 PLANNED`. Finishing the only task shows `1 / 1 DONE`. Two other slots remain available.
- **Paste a list.** Tap **+** and paste one title per line. Edit the list, then tap **Add** with the task count. Blank lines disappear. Repeated titles stay in the list. Notes and deadlines apply to the whole batch. If a paste is too large, split it into smaller lists.
- **Share a link or text.** Choose **3 Things** from Android’s Share menu. Edit the title and tap **Add task**. The original stays in notes. Cancel to leave Inbox unchanged.
- **Set a deadline.** Tap **Add deadline** during capture or open a task by its title. Moving a task to another day keeps its deadline. Tap **×** beside the due date to remove it.
- **Change a full day.** In Inbox, tap the up arrow beside the task you want. Pick a priority to replace or tap **Cancel**. The displaced task returns to Inbox if open. Finished work stays in History.
- **Find a completion.** Open **Inbox → History** and search by title. The weekly total starts on Monday. The seven-day view counts each day with at least one finished priority once, including today.
- **Set a reminder.** Open **Inbox**, tap the bell, choose a local time and tap **Turn on**. Allow notifications if Android asks. Android may delay delivery. The reminder appears only for unfinished priorities. Snooze for 15 minutes when there’s time left today, or use the bell to turn reminders off.
