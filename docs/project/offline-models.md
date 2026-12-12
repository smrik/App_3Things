# Offline task help

**Development build · 12 December 2026** · [Try it in the app](../using-3-things.md#get-help-starting-a-task)

The app includes a small English model. It reads a priority title and picks editable steps from a list of common activities. **Help me start** shows one suggestion, even for an unfinished priority with saved steps. **Show more steps** reveals the remaining suggestions for that priority in the same draft. The app saves only after approval. To write steps by hand, open **More options** in the priority’s details.

For “Book a dentist appointment”, the first step is “Find the dentist’s phone number or booking page.” The matcher can get the activity wrong. Both models treated “Reserve a slot for the dog's yearly checkup” as travel. Choosing the right category also leaves room for a poor first step. Check usefulness with people during the pilot.

## Why these models

The initial unsigned release APK measured **14.8 MB** against the 200 MB target. Only the starter ships in the APK. Sizes below use decimal megabytes.

| Candidate | Model file | Matches on 75 unseen titles | Decision |
| --- | ---: | ---: | --- |
| [Potion 2M](https://huggingface.co/minishlab/potion-base-2M/tree/389b9f64be5aa4ae7a6bc6fe95ef20ce485ae5da) | 7,559,256 bytes | 64 | Include in the app for first use offline |
| [Potion 8M](https://huggingface.co/minishlab/potion-base-8M/tree/bf8b056651a2c21b8d2565580b8569da283cab23) | 30,236,760 bytes | 66 | Offer as an optional download |

We tried [SmolLM2 135M Instruct, Q4_K_M](https://huggingface.co/bartowski/SmolLM2-135M-Instruct-GGUF) for free-form generation first. It took 105,454,432 bytes. We tried two prompts on six tasks covering a dental appointment, a bill, the kitchen, a work update, packing and tax receipts. Neither prompt yielded three relevant steps on any of the six tasks. One answer to “Pay the electricity bill” suggested saving power. This was an exploratory CPU test with llama.cpp, temperature zero and a 96-token limit. Other prompts and models may behave differently.

## How matching works

The [Kotlin matcher](../../app/src/main/java/com/example/ai/TaskCoach.kt) reads up to 512 characters of a title. It splits words into pieces from a shared vocabulary, adds their vectors and normalizes the result. It compares the result with short [example phrases](../../app/src/main/assets/coach/actions.tsv), giving extra weight to the opening words. A weak match gets general steps. The model cannot invent custom instructions or understand a task’s private context.

**Help me choose** uses a separate [ordering rule](../../app/src/main/java/com/example/data/PlanSuggestions.kt). Earlier deadlines come first. Older tasks break ties. Tasks without a deadline follow. The proposal fits the selected day’s open slots. The person can swap tasks or decline the plan. A transaction checks the reviewed tasks and available space before assigning them.

## What stays on the phone

- Matching uses the title only. Notes and history stay outside the model. There is no remote inference, training on personal data or analytics. Android system backups follow the app’s separate [backup settings](../../app/src/main/AndroidManifest.xml).
- Only **Download** or **Retry** starts a request to Hugging Face for the optional weights. The host can see the connection and requested file. The request contains no task data.
- The [installer](../../app/src/main/java/com/example/ai/ModelStore.kt) checks free space, downloads over HTTPS and verifies both length and SHA-256 before renaming a temporary file. The model lives in private app storage excluded from backup. **Use Potion 8M** is a separate choice. Removing it restores the starter. A failed transfer leaves the starter available.
- Minish Lab publishes the weights under MIT. The shared vocabulary derives from BERT under Apache 2.0. Open **Inbox → Menu → On-device models → Model licenses** to review the [bundled notices](../../app/src/main/assets/coach/NOTICE.txt). Recheck terms and update the pinned hashes, vocabulary and tests before replacing a model.

## Reproduce the comparison

We used 48 synthetic English titles for development and 50 more for calibration. After the examples and thresholds were fixed, a separate reviewer supplied [75 new titles](../../app/src/test/resources/coach/validation.tsv), three per expected category. The table counts exact category matches. The test measures neither the quality of each step nor whether someone finished the task. Both models matched 63 titles. The larger one recognized three that the starter missed and missed one that the starter recognized.

After [Android setup](../getting-started.md#android), run the tests from the repository root. Omit the first two commands for the starter alone.

```sh
mkdir -p app/build/coach
curl -fL 'https://huggingface.co/minishlab/potion-base-8M/resolve/bf8b056651a2c21b8d2565580b8569da283cab23/model.safetensors' -o app/build/coach/potion-8m.safetensors
./gradlew :app:testDebugUnitTest --tests 'com.example.ai.*' --rerun-tasks
./gradlew :app:assembleRelease -PunsignedRelease
```

[The benchmark](../../app/src/test/java/com/example/ai/PotionTest.kt) verifies file digests and writes per-title results to `app/build/reports/coach/`. In one host JVM run the starter loaded in 17 ms and the larger model in 34 ms. Median warm matches on the final set took 135 µs and 216 µs respectively. These timings exclude the phone’s UI and asset loading path. Check the unsigned APK size in `app/build/outputs/apk/release/`.

## Verification record

**Pilot 1.0, 12 December.** All 80 host tests passed. A second visual review covered ten 320 dp renders across light and OLED dark. The separate [owner trial](private-pilot.md) APK measured 14,768,498 bytes. Its test signature, app ID, alignment and bundled model digest were verified. The regular unsigned release APK measured 14,760,294 bytes.

**Pilot 1.1, 12 December.** All 87 host tests passed, including cancel and retry, saving edited suggestions and undoing deletion. An independent reviewer checked 16 renders at 320 dp in light and OLED dark. All eight Today renders matched the previous pilot byte for byte. The 14,768,494-byte pilot APK uses version code 2 and the same app ID and test key as Pilot 1.0. We verified its signature, alignment, backup setting and bundled model digest.

**Pilot 1.2, 12 December.** Both local models now recognize “Finally deal with those emails” as clearing an email backlog. The first suggestion is “Open the most recent unread email.” The 14,801,346-byte APK has the same test key and application ID as Pilot 1.1, with version code 3. All 107 Android host tests passed, including the local [phone connector test](phone-assistant.md#local-test-results). The new connector stays off until the person chooses to pair it.

Device checks remain open. The API 36 software emulator installed the debug app, then Android’s package service restarted during installation of the pilot and test APKs. We could not verify a launch or collect device timings. Repeat on a physical phone or a hardware-accelerated emulator before release.

## Before the private pilot

1. On a spare test phone, use `./gradlew :app:connectedDebugAndroidTest`. The [device test](../../app/src/androidTest/java/com/example/LocalCoachDeviceTest.kt) reports first-use time, median warm time over 40 requests and process memory before and after. Record the device, Android version and active model. Repeat on a low-memory phone.
2. Start offline on a clean install. Edit and cancel suggestions, save a first step and check it off. Confirm the same task and notes survive a restart. Review the Inbox proposal without accepting it. Check large type, TalkBack and the keyboard.
3. Interrupt a download, retry, switch models, go offline and restart. Verify a model survives a compatible upgrade. Remove it and try the starter again. Test low storage. Separately test a signed upgrade with existing tasks. Keep the signed app’s data away from debug installs.
4. Ask the owner to try real tasks before the [small pilot](private-pilot.md). Record whether the first action was useful, what needed editing and when a suggestion was distracting. Collect examples only with consent.
