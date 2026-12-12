# Private pilot

**Status · Preparing the owner trial.** No testers have been invited. Start with one Android phone and sample tasks. The goal is to learn whether the app makes it easier to choose a task, get started and come back after a missed day.

## Install the trial

Use the **3 Things Pilot** APK. It has a separate app ID and starts with its own empty database. You can keep the signed **3 Things** app installed. Check the name in Android’s install prompt and open **3 Things Pilot** from the launcher. If Android asks to replace the regular **3 Things** app, cancel.

Keep the trial to sample tasks. Its local test key differs from the release key. Pilot tasks stay separate from the regular app. When finished, uninstall **3 Things Pilot** to discard its local data. Test an in-place upgrade of the signed app separately on a spare device using the [release checks](workflow.md#ship).

Developers can [build the pilot locally](../getting-started.md#build-the-owner-trial).

## First session

Begin in airplane mode with an empty board. Leave one slot open if that feels right. Stop whenever the steps become tiring.

1. Tap **+** and paste the four lines below. Check the titles, save, then open **Inbox**. The four tasks should appear once each.
2. Open **Return library books** and set its deadline to today. Tap **Help me choose**. Look at the proposed day, then cancel. Check that all four tasks are still in Inbox.
3. Reopen the suggestion. Pick only **Book a dentist appointment** and **Return library books**. Approve. Today should have two priorities and one empty slot.
4. Tap the dentist task and try **Help me start**. Decide whether you could actually do that first action now. Cancel. Try **Break it down**, edit one step and save. Check off the first step, close the app and reopen it. The edit and checkmark should remain.
5. Finish **Return library books**. Find it in **Inbox → History**. Leave the dentist task unfinished.

```text
Book a dentist appointment
Return library books
Pack for the weekend
Write the project update
```

## Come back another day

Reopen the app after the local date changes. The unfinished dentist task should be in Inbox once with its steps intact. The completed library task should remain in History. Open the app again and check for duplicates. Pick one task for today and leave the other slots empty.

If you want to compare models, open an unfinished priority and follow [Choose an offline model](../using-3-things.md#choose-an-offline-model). Downloading uses a connection. Go offline again and compare both models on the same title before saving any steps. A vague task like “Loose ends” can expose a confusing suggestion. Try cancelling it and writing your own step.

## Record what happened

Use one row per attempt. Keep notes on the device unless the tester agrees to share them. Omit real titles, names, links and screenshots containing private information.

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

Check for missing tasks, duplicates, incorrect dates, unapproved writes or unexpected sharing. Reproduce and resolve any of these before expanding the pilot. Review whether suggested steps helped and whether the larger model earned its download. Use the [device checklist](offline-models.md#before-the-private-pilot) alongside this trial. The next group is 5–10 private testers after the owner review.
