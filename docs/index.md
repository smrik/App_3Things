# 3 Things

3 Things helps you choose up to three priorities for a day. You can start with one. The Android app works offline without an account.

**Current work · Build** — [Recover unfinished tasks after missed days](../PLAN.md#next-change). The [Android release](https://github.com/smrik/App_3Things/releases/tag/v1.0.12) uses a local database. The separate MCP prototype cannot read or change that database.

## How a task moves

```mermaid
flowchart TD
    Capture["Quick add"] --> Inbox["One Inbox"]
    Inbox --> Choose{"Free slot on the chosen day?"}
    Choose -->|Yes| Plan["Choose a slot from 1 to 3"]
    Choose -->|No| Keep["Keep the task in Inbox"]
    Plan --> Done{"Completed?"}
    Done -->|Yes| Visible["Keep it visible until cleared"]
    Visible --> Clear["Free the slot and keep the completion"]
    Done -->|Still open on a past day| Recover["Planned change · Return it to Inbox once"]
    Recover --> Inbox
```

[Read the full task rules](project/product.md#daily-planning) or [compare the current and planned data paths](project/architecture.md#what-runs-today).

## Run the Android checks

From the repository root, [prepare the SDK and debug key](getting-started.md#android) once. Then run

```sh
./gradlew :app:verifyRoborazziDebug :app:assembleDebug
```

Find the APK at `app/build/outputs/apk/debug/app-debug.apk`. Use a test device for a debug build. For a signed phone install, [use Obtainium](../README.md#install-or-update-with-obtainium).

## Find a guide

| I want to… | Start here |
| --- | --- |
| Understand what to build | [Product specification](project/product.md) · [Roadmap and acceptance checks](../PLAN.md) |
| Understand how it works | [Architecture](project/architecture.md) · [Assistant permissions](project/architecture.md#assistant-access) |
| Run a test | [Android and MCP setup](getting-started.md) · [Phone layout checks](getting-started.md#review-the-board) |
| Understand a choice | [Product decisions](decisions/index.md) · [Today design log](../design/DESIGN.md#android-today-decision-log) |
| Plan or release a change | [Project workflow](project/workflow.md) · [Writing guide](writing.md) |

[Repository](https://github.com/smrik/App_3Things) · [Issues](https://github.com/smrik/App_3Things/issues) · [Builds](https://github.com/smrik/App_3Things/actions/workflows/build.yml) · [Releases](https://github.com/smrik/App_3Things/releases)
