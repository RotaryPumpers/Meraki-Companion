# Meraki Companion 0.4.71 Beta 5.5

Build 116 uses a local JDK 21. Set JAVA_HOME to that JDK and COMPANION_VISUALIZER_CLIENT_ID to the registered public client ID before running the Gradle build.

Open this directory in Android Studio to build the app. The bundled APK is version code 116 and uses the same release certificate as public Beta 5.2.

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
