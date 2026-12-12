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

These instructions apply to the development build and **3 Things Pilot**. The signed v1.0.12 release still works as described above.

- **Choose one thing.** An empty day reads `0 PLANNED`. Finishing the only task shows `1 / 1 DONE`. Two other slots remain available.
- **Switch themes.** Use the sun or moon on **Today**. The theme applies throughout the app.
- **Paste a list.** Tap **+** and paste one title per line. Edit the list, then tap **Add** with the task count. Blank lines disappear. Repeated titles stay in the list. Notes and deadlines apply to the whole batch. If a paste is too large, shorten the shared notes or split the list into smaller batches.
- **Share a link or text.** Choose **3 Things** from Android’s Share menu. Edit the title and tap **Add task**. The original stays in notes. Cancel to leave Inbox unchanged.
- **Set a deadline.** Tap **Add deadline** during capture or open a task in Inbox. For a priority, tap its title, then **More options**. Moving a task to another day keeps its deadline. Tap **×** beside the due date to remove it.
- **Move a priority.** Tap its title, then **More options** to change its position, move it to tomorrow or return it to Inbox. A finished priority shows **Clear completed** directly in its details.
- **Change a full day.** In Inbox, tap **Plan** beside the task you want. Pick a priority to replace or tap **Cancel**. The displaced task returns to Inbox if open. Finished work stays in History.
- **Delete an Inbox task.** Tap its title and choose **Delete task**, or swipe the row left. Either way, tap **Undo** right away to bring it back. The pilot removes the **×** from each Inbox row.

### Get help starting a task

1. Tap an unfinished priority’s title to see its saved notes, deadline and steps. Tap **Help me start**, even if you already have steps.
2. Review one suggested action. For “Book a dentist appointment”, the first suggestion is to find the dentist’s phone number or booking page. If you already have all the suggested steps, you can type your own.
3. If there are more ideas, tap **Show more steps** to see them in the same editor. Your edits stay in place. Remove suggestions or add your own.
4. Tap **Save step** or **Save steps** to add the draft to your list. Your saved steps and checkmarks stay in place. **Cancel** discards the draft.

The model matches English titles to a small set of common tasks. It can miss what you mean, especially with vague titles. To write your own list, open the priority and tap **More options**, then **Add steps** or **Edit steps**.

### Plan from Inbox

Tap **Plan** beside a task to put it in the first open slot on the selected day.

**Help me choose** appears in Inbox when there’s room on the selected day. It puts the earliest deadlines first, followed by the oldest tasks. Uncheck any suggestions you don’t want. Confirm the plan to fill empty slots or cancel to leave everything in Inbox.

The task list and **+** are right in Inbox. Tap **Menu** to find these controls.

- **History** lets you search finished work by title. The weekly total starts on Monday. The seven-day view counts each day with at least one finished priority once, including today.
- **Reminders** lets you choose a local time and tap **Turn on**. Allow notifications if Android asks. Android may delay delivery. The reminder appears only for unfinished priorities. Snooze for 15 minutes when there’s time left today, or return to **Reminders** to turn it off.
- **ChatGPT** opens the optional [phone pilot](project/phone-assistant.md) connection. With a private host, you can ask for steps in chat, open the task and tap **Review steps**. Edit and save what helps, or tap **Discard draft**.
- **On-device models** lets you [choose the model](#choose-an-offline-model) used by **Help me start**.

### Choose an offline model

The included Potion 2M works immediately in airplane mode. It uses only the priority title. Notes, completion history and personal examples are outside the model’s input.

For another option, tap **Inbox → Menu → On-device models → Download**. Android fetches Potion 8M from Hugging Face. Allow 30.3 MB of storage. After verification, tap **Use Potion 8M** to switch. **Use Potion 2M** switches back. **Remove Potion 8M** frees the space and leaves the starter available.

Both models match titles on the phone. The larger one recognized a few more titles in our [sample check](project/offline-models.md). Both can make mistakes.
