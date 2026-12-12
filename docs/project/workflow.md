# Project workflow

**Current stage · Build.** Verify the [offline changes](../using-3-things.md#in-the-development-build) on a populated phone before release. See [the next change](../../PLAN.md#next-change) for upcoming work. Use [GitHub Issues](https://github.com/smrik/App_3Things/issues) to find related work and the [roadmap](../../PLAN.md) to check dependencies.

## Idea

Describe the problem in one sentence from the person’s point of view. For example, “I opened the planner on Monday and could no longer find an unfinished task from Friday.” Define one observable result for that person.

## Explore

Read the [product rules](product.md), [architecture](architecture.md) and [decisions](../decisions/index.md). Reproduce the problem with sample tasks. If a choice depends on device limits or behavior, run the smallest experiment that answers it. Record the evidence and what would change the decision.

## Build

1. Check `git status --short --branch`. Keep unrelated work separate. Choose one acceptance check from the roadmap.
2. Reproduce the old behavior in a test. Change the smallest part of the task flow that can satisfy the new rule.
3. [Run the checks](../getting-started.md) for the affected component. Verify important behavior directly when a test covers only startup.

| Change | Also verify |
| --- | --- |
| Planning or storage | Open an occupied board, retry the action, undo it and restart offline. For schema changes, upgrade a populated v3 database. |
| Today layout | [Review both themes](../getting-started.md#review-the-board) at both widths. Check large text, screen reader labels, rapid taps and reduced motion. |
| Connector or sync | Test isolated accounts, consent, retries, stale edits and revocation. Run the connector suite separately from Android CI. |
| Documentation | Open the [hub](../index.md), follow changed links, inspect diagrams and run the relevant commands. |

Keep a change reviewable on its own. Summarize the observed result, checks and any remaining risk. Update the [decision log](../decisions/index.md) when a durable choice changes.

## Ship

**A push to `main` can publish an Android release, even for documentation alone.** A pull request runs validation without publishing. For release work, confirm the intended change and review the [Build workflow](../../.github/workflows/build.yml) and [signing configuration](../../README.md#configure-release-signing).

1. Verify the package ID, certificate fingerprint and increasing version code. Test an upgrade on a spare device with existing tasks. Never put signing keys in the repository.
2. Check [Actions](https://github.com/smrik/App_3Things/actions/workflows/build.yml) for host verification and device tests on API 31 and 35. The [identity test](../../app/src/androidTest/java/com/example/ExampleInstrumentedTest.kt) checks the package. The [offline model test](../../app/src/androidTest/java/com/example/LocalCoachDeviceTest.kt) checks the packaged model and records memory and timing. Exercise the changed task flow separately and follow the [pilot checks](offline-models.md#before-the-private-pilot).
3. On the release commit, confirm signing and publishing completed. Open [Releases](https://github.com/smrik/App_3Things/releases) and verify the tag, signed APK and `SHA256SUMS`. In the directory with both downloads, run `sha256sum -c SHA256SUMS`.
4. Refresh the repository in Obtainium. Verify an in-place update preserves tasks and the changed behavior works offline. Record the version and observed result.

If validation fails, inspect the test artifacts before retrying. If a public build has a regression, stop further rollout and prepare a corrected build with a higher version code and the same certificate. Preserve the device database. A code revert alone cannot restore lost rows.

[Docs hub](../index.md) · [Writing guide](../writing.md)
