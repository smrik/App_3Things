# Private pilot

**Status · Owner trial.** The first email backlog example produced generic advice. Pilot 1.2 adds a more specific offline suggestion and a [private MCP test](phone-assistant.md). Start with one Android phone and sample tasks. The goal is to learn whether the app makes it easier to choose a task, get started and come back after a missed day.

## Install the trial

Use the **3 Things Pilot 1.2** APK. A fresh install starts with its own empty database. If you have the earlier pilot, install the update over it to keep your sample tasks. You can keep the signed **3 Things** app installed. Check the name in Android’s install prompt and open **3 Things Pilot** from the launcher. If Android asks to replace the regular **3 Things** app, cancel.

Keep the trial to sample tasks. Its local test key differs from the release key. Pilot tasks stay separate from the regular app. When finished, uninstall **3 Things Pilot** to discard its local data. Test an in-place upgrade of the signed app separately on a spare device using the [release checks](workflow.md#ship).

Developers can [build the pilot locally](../getting-started.md#build-the-owner-trial).

## First session

Begin in airplane mode. The counts below assume an empty board. Leave one slot open if that feels right. Stop whenever the steps become tiring.

1. Tap **+** and paste the four lines below. Check the titles, save, then open **Inbox**. The four tasks should appear once each.
2. Open **Return library books** and set its deadline to today. Tap **Close**, then **Help me choose**. Look at the proposed day, then cancel. Check that all four tasks are still in Inbox.
3. Reopen the suggestion. Pick only **Book a dentist appointment** and **Return library books**. Approve. Today should have two priorities and one empty slot.
4. Open the dentist priority and tap **Help me start**. Would the first suggestion help you begin? Edit it, then tap **Show more steps**. Check that the editor keeps your wording and shows more ideas for the dentist task. Cancel and check that nothing was saved.
5. Try **Help me start** again. Edit and save one step. Check it off, close the app and reopen it. The edit and checkmark should remain. Check that **Help me start** is still available. Under **More options**, find **Edit steps**, the deadline and the controls for moving the priority.
6. Finish **Return library books**. Tap its title and look for **Clear completed**. Tap **Close**. Find the completion in **Inbox → Menu → History**. Leave the dentist task unfinished.

```text
Book a dentist appointment
Return library books
Pack for the weekend
Write the project update
```

## Come back another day

Reopen the app after the local date changes. The unfinished dentist task should be in Inbox once with its steps intact. The completed library task should remain in History. Open the app again and check for duplicates. Pick one task for today and leave the other slots empty.

In **Inbox**, look for the list, **+** and **Help me choose**. Tap **Menu** to find **History**, **Reminders** and **On-device models** together. Return to **Today** to change the theme.

Tap **Plan** beside a task to fill an open slot on the selected day. Check that the task leaves Inbox.

Try both ways to delete a sample Inbox task. Tap its title, choose **Delete task** and tap **Undo**. Then swipe the restored row left and tap **Undo** again. Check that the task appears once after each undo.

To compare models, follow [Choose an offline model](../using-3-things.md#choose-an-offline-model). Downloading uses a connection. Go offline again and compare both models on the same title before saving any steps. A vague task like “Loose ends” can expose a confusing suggestion. Try cancelling it and writing your own step.

## Record what happened

Use a fresh copy of the table for each attempt. Keep notes on the device unless the tester agrees to share them. Omit real titles, names, links and screenshots containing private information.

| What to record | Example only |
| --- | --- |
| App build, phone, Android version and model | Development build · spare phone · Android 15 · Potion 2M |
| What the person tried | Start a task from Inbox |
| What happened | Opened a priority, asked for one action, changed the wording |
| Was it easier to begin? | Yes, after editing |
| What got in the way? | The first suggestion assumed a phone call |
| Did the app change anything unexpectedly? | No |

Ask what the person did next and what they would remove. A skipped day or a choice to plan only one thing is a normal outcome.

## Review with the owner

Check for missing tasks, duplicates, incorrect dates, unapproved writes or unexpected sharing. Reproduce and resolve any of these before expanding the pilot. Review whether suggested steps helped and whether the larger model earned its download. Use the [device checklist](offline-models.md#before-the-private-pilot) alongside this trial. Follow [the invitation plan](../../PLAN.md#device-and-hosting-checks) before sharing a tester build. Pilot 1.2 preselects both private detail options for the owner.
