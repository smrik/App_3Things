---
layout: DocsHome
title: Documentation
sidebar: false
search: false
---

# Project overview

3 Things helps you choose up to three priorities for a day. You can start with one. The Android app works offline without an account.

[Using 3 Things](using-3-things.md) · [Install or update](../README.md#install-or-update-with-obtainium) · [Run docs](writing.md#run-the-docs)

**Development build** — [Try offline task help, automatic recovery, deadlines, Android Share, History and reminders](using-3-things.md#in-the-development-build). The [Android release](https://github.com/smrik/App_3Things/releases/tag/v1.0.12) uses a local database. The [MCP phone pilot](project/phone-assistant.md) can share the planner for draft suggestions after you connect. The standard connector has its own list.

## How a task moves

```mermaid
flowchart TD
    Capture["Quick add, paste or share"] --> Inbox["One Inbox"]
    Inbox --> Choose{"Free slot?"}
    Choose -->|Yes| Plan["Choose slot 1, 2 or 3"]
    Choose -->|No| Keep["Keep in Inbox"]
    Keep -->|Choose a replacement| Plan
    Plan --> Done{"Completed?"}
    Done -->|Yes| Visible["Keep visible until cleared"]
    Visible --> Clear["Keep the completion record"]
    Done -->|Past day, still open| Recover["Return to Inbox once"]
    Recover --> Inbox
```

On a full day, choose a priority to replace or leave the task in Inbox. Clearing a completed priority frees its slot and keeps the record. Automatic recovery is available in the development build. The signed v1.0.12 release still uses [manual rollover](using-3-things.md#pick-up-yesterdays-work).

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
| Continue development | [Next change](../PLAN.md#next-change) · [Device and hosting checks](../PLAN.md#device-and-hosting-checks) |
| Understand what to build | [Product specification](project/product.md) · [Roadmap and acceptance checks](../PLAN.md) |
| Understand how it works | [Architecture](project/architecture.md) · [Assistant permissions](project/architecture.md#assistant-access) |
| Run a test | [Android and MCP setup](getting-started.md) · [Phone layout checks](getting-started.md#review-the-board) |
| Understand a choice | [Product decisions](decisions/index.md) · [Today design log](../design/DESIGN.md#android-today-decision-log) |
| Plan or release a change | [Project workflow](project/workflow.md) · [Writing guide](writing.md) |

[Repository](https://github.com/smrik/App_3Things) · [Issues](https://github.com/smrik/App_3Things/issues) · [Builds](https://github.com/smrik/App_3Things/actions/workflows/build.yml) · [Releases](https://github.com/smrik/App_3Things/releases)
