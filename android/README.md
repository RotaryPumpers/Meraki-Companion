# Meraki Companion 0.4.72 Beta 6.2

Build 155 uses a local JDK 21 and Android SDK 35. Set JAVA_HOME to that JDK and COMPANION_VISUALIZER_CLIENT_ID to the registered public client ID before running the Gradle build.

Open this directory in Android Studio to build the app. The release APK is version code 155, minimum Android 8.0 (minSdk 26), and uses the same release certificate as public Beta 5.2 to 5.5 (SHA-256 7c2a4afc1d62416aab91dd1d84f8f17b8d4609aca5b71379a86ce8427ee91521).

Run `:app:testDebugUnitTest`, `:app:testDemoUnitTest`, `:app:lintRelease` and `:app:assembleRelease`. `NativeScreensTest` and `EdgeCaseScreensTest` draw the screens with Robolectric native graphics at 395 × 880 dp and font size 150 %, using made-up data.

The APK includes the signed machine package beta-0.3.0 and its installer for **Set up your Meraki**. The machine package signing key is not in this repository.

## Build 155 validation

Debug: 125 passed, 0 failed, 2 skipped. Demo: 146 passed, 0 failed, 2 skipped. Release lint: 0 errors, 132 warnings. Four skipped cases are opt-in MQTT tests.

## Earlier notes

- Care counts a backflush after the program ends and the machine stays idle for three seconds. High-flow group flushes without a grind in the previous two minutes appear under Care → Machine health → Group flush history.
- Automatic entries count one program run across pump pulses that fall within the settling window.
- Record shows **Waking your machine…** during automatic reconnect attempts.

## Changes in 0.4.68

- Both Care actions use **Mark Done**.
- Shot Detail labels the grinder reading **Actual dose**. The ratio uses that measured reading when available and uses **Target dose** only when no grind measurement was recorded.
- The nonworking **Brew screen** item has been removed from Shot options.
- Shot options keep **Visualizer** and label the import action **Beanconqueror**.
- Returning from Shot Detail restores the previous position in Your shots.

## Care tab updates

- The fourth navigation tab is labeled **Care**. Internal storage remains `maintenance-v1.json`, preserving 0.4.64 data and exports.
- Water amount choices are presented on two rows; “Other” remains a single word. The amount entry visibly identifies litres with an `L` suffix.
- Water choices now distinguish **RO + minerals**, **RO (nothing added)**, **Distilled + minerals**, and **Distilled (nothing added)**. Existing `ro` and `distilled` values stay valid and display as “mineral status not recorded”, since earlier entries did not capture additive status.
- Hardness prompts are shortened to **ppm (optional)** and **°dH (optional)**.
- Care logs are phone-only; Companion does not operate valves, start cleaning programs, or change the machine. Gear → Help & updates → Send to support includes a privacy-filtered copy of `maintenance-v1.json`.

The existing Sage palette is retained: background `#F6F8F6`, white cards, dark green text, Sage accent, pale green highlights, and 2dp copper card borders.

## Opt-in MQTT integration tests

These remain skipped in the standard test run. To run them with a local test broker, provide `MQTT_TEST_USER` and `MQTT_TEST_PASSWORD` in the environment along with `MQTT_TEST_PORT` (plain MQTT), or `MQTT_TEST_TLS_PORT`, `MQTT_TEST_TRUSTSTORE` and `MQTT_TEST_TRUSTSTORE_PASSWORD` (TLS). Do not commit credentials or truststores. The TLS probe unit test generates a temporary, self-signed local fixture, and does not use the app signing key.
