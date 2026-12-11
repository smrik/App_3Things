# 3 Things development plan

The first milestone is a daily board that works offline and makes it easy to choose three tasks. Each row is a separately testable change. Keep the existing Android project layout and the Obtainium release workflow.

| Order | Task | Acceptance check |
| --- | --- | --- |
| 1 | Simplify the board. Give task titles visual priority, use one selection accent, and remove redundant labels. | Add a priority, complete it, and switch dates. Review empty and populated boards at phone width, large text, and in dark mode. |
| 2 | Debug task state. Trace archive, undo, reorder, rollover, widget and notification updates. | Clearing a completed priority frees its slot and preserves history. The inbox contains actionable tasks. Two quick moves cannot assign the same slot twice. The widget shows today even while browsing another date. |
| 3 | Refine motion. Give completion a brief check animation and make the transition between inbox and priority legible. | Try rapid taps, undo, and disabled system animations. Each action leaves a clear final state. |
| 4 | Improve capture and imports. Start with pasted lines and Android text sharing. Let the user review and edit titles before adding them to the inbox. | Blank lines, repeated shares, cancellation and multiline input have predictable results. Importing preserves the three chosen priorities. |
| 5 | Add optional nudges. Let the user choose a reminder time, snooze it, or turn it off. | Test permission denial, time-zone changes and clearing the last open task. The reminder opens the relevant day. |
| 6 | Establish opt-in sync. Keep Room usable offline, add a tested Room migration, stable external task IDs and revision checks, and scope server records to their owner. | A phone edit and a remote edit converge after reconnect. A stale write reports a conflict. Disconnecting stops remote access. |
| 7 | Prove one remote MCP workflow. Expose list, create and edit over authenticated HTTPS. Default new tasks to the inbox. Keep service credentials on the server. | Connect one ChatGPT account, create a task, see it on the phone, then edit it from both ends. Retrying a create produces one task. Verify isolation between two accounts and revoked access. |
| 8 | Qualify additional clients. Check Claude and the specific Gemini client separately. Record the supported setup, authentication and limitations for each. | Repeat the same create/edit round trip in each supported client before advertising it. Treat the existing in-app Gemini breakdown as a separate feature. |
| 9 | Prepare a Google Play internal test. Verify app identity, signing compatibility with Obtainium, version codes, current target API requirements, privacy disclosures, data deletion and the signed app bundle. | Install from the internal track, upgrade with existing tasks, exercise sync and offline use, and verify the Obtainium release still updates. Public rollout is a later decision. |

## First pass

The board now uses one priority accent, shows the day number in the date selector and puts secondary task actions in a menu. The archive regression test exercises adding, completing and clearing a priority through the Android UI. The inbox query excludes archived tasks, including completed records created by earlier versions.

The December 11 phone review covered the three-zone board at 320 dp and 393 dp in both themes. The next layout check covers long titles and expanded subtasks at large font sizes. [Today decision log](design/DESIGN.md#android-today-decision-log)

## Development environment

From the cloud checkout, activate the installed Android tools and run the same host checks used by CI.

```bash
cd /workspace/App_3Things
source /workspace/android-dev/activate.sh
./gradlew :app:verifyRoborazziDebug :app:assembleDebug
```

Android device checks run in the repository's [build workflow](.github/workflows/build.yml).
