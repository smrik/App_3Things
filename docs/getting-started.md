# Install and run

To use 3 Things on your own phone, [install the signed APK with Obtainium](../README.md#install-or-update-with-obtainium). For development, run the following commands in Bash from the repository root.

## Android

Use JDK 21, the Android SDK with platform `android-36.1`, Build Tools `36.0.0` and platform-tools. Set `ANDROID_HOME` to your SDK path. The [Gradle wrapper](../gradle/wrapper/gradle-wrapper.properties) selects Gradle 9.3.1. The first run downloads build dependencies. Local tasks need no API key.

The [debug configuration](../app/build.gradle.kts) expects `debug.keystore` in the project root. If it is missing, generate the same kind of disposable **debug** key as CI. Keep your release key separate.

```sh
if [ ! -e debug.keystore ]; then
  keytool -genkeypair -keystore debug.keystore -storepass android \
    -alias androiddebugkey -keypass android -keyalg RSA -keysize 2048 \
    -validity 7 -dname "CN=Local debug" -noprompt
fi
./gradlew :app:verifyRoborazziDebug :app:assembleDebug
```

Expect `BUILD SUCCESSFUL` and `app/build/outputs/apk/debug/app-debug.apk`. See the [host test sources](../app/src/test/java/com/example/) and the generated report at `app/build/reports/tests/testDebugUnitTest/index.html`.

On a spare emulator or device running API 24 or newer, with `adb` on the path, run

```sh
adb devices
./gradlew :app:installDebug
adb shell am start -W -n com.aistudio.threethings.bkhvmz/com.example.MainActivity
./gradlew :app:connectedDebugAndroidTest
```

The board opens on Today. Debug and signed builds use the same package ID with different keys. If Android rejects an update, switch to a clean emulator. Uninstalling the signed app can erase its local tasks.

## Build the owner trial

After Android setup, package **3 Things Pilot 1.2** with the same local test key as the first pilot.

```sh
./gradlew :app:assemblePilot -PreleaseVersionCode=3 -PreleaseVersionName=1.2
```

The result is `app/build/outputs/apk/pilot/app-pilot.apk`. Check the label **3 Things Pilot** and app ID `com.aistudio.threethings.bkhvmz.pilot`. The pilot has separate storage, disables Android cloud backup and works alongside the signed app. Android checks the key and version code when updating an existing pilot install. Use [the owner trial](project/private-pilot.md) to check the workflow. Only the release build goes through Obtainium.

## Review the board

```sh
./gradlew :app:testDebugUnitTest --tests com.example.TodayRenderTest --rerun-tasks
```

Open the PNGs in `app/build/outputs/previews/`. Check light and dark at 320 dp and 393 dp. Select a neighboring date. The fill should follow the selection and the thin outline should stay on today. Compare the three rows and rails with the [design record](../design/DESIGN.md#android-today-decision-log). Check the Inbox and History previews at 320 dp. Test a long title with large text on a device as well. The [accessibility test](../app/src/test/java/com/example/AccessiblePlannerTest.kt) exercises a 150% font scale and scrolling through subtasks.

## Connector prototype

The connector needs Python 3.11 or newer, SQLite 3.35 or newer and [uv](https://docs.astral.sh/uv/getting-started/installation/). Start at the repository root.

```sh
cd connector
uv sync --locked
uv run --locked python -m unittest discover -s tests -v
uv run --locked python bundle.py
```

Expect `OK` from the tests and a desktop extension plus a source archive in `dist/`. The tests use temporary databases and local connections. The [phone pilot](project/phone-assistant.md) uses its own host mode. On Linux and macOS, run `./gradlew :app:testDebugUnitTest --tests com.example.PhoneInteropTest --rerun-tasks` from the repository root after setting up the connector. The Android test sends synthetic requests to an in-process Python server and uses the MCP SDK to propose steps. It skips when `connector/.venv/bin/python` is unavailable. Only use test data when evaluating [the current permissions](project/architecture.md#assistant-access).

[Docs hub](index.md) · [Cloud environment](../PLAN.md#development-environment) · [CI workflow](../.github/workflows/build.yml)
