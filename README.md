<h1 align="center">Meraki Companion</h1>

<p align="center">
  
  <img src="docs/media/companion-shot.gif" width="320" alt="A live shot in Companion">
  <br>
  <sub>A real shot recorded live with Companion Beta 6.0 (shown at 2× speed)</sub>
</p>

**Full-speed recording**

https://github.com/user-attachments/assets/69837635-6748-4ed8-a9be-f853203becb2


<p align="center"><b><a href="https://github.com/RotaryPumpers/Meraki-Companion/releases/tag/v0.4.73-beta.6.3">Download Android Beta 6.3</a></b> · <a href="docs/videos/Setup-from-phone.mp4">Watch setup from the phone (44 s)</a></p>

<p align="center">
  <img src="https://img.shields.io/badge/Companion-0.4.73%20build%20169-7d987d" alt="Companion version 0.4.73 build 169">
  <img src="https://img.shields.io/badge/Android-8.0%2B-454a4d" alt="Android 8.0 or later">
  <img src="https://img.shields.io/badge/iPhone%20%26%20iPad-15%2B-454a4d" alt="iOS and iPadOS 15 or later">
  <a href="LICENSE"><img src="https://img.shields.io/badge/license-MPL--2.0-454a4d" alt="Mozilla Public License 2.0"></a>
  <img src="https://img.shields.io/badge/status-Beta%206.3-7d987d" alt="Beta 6.3">
</p>

**Meraki Companion** is an independent app for Meraki espresso owners on Android, iPhone, and iPad. Follow an extraction as it happens, replay and compare your shots, and keep the recipe and tasting notes together so you can dial in your next cup.

> [!CAUTION]
> **Installing Companion on your machine is at your own risk.** It changes how the Meraki display starts. If something goes wrong, the display may not start, and in the worst case the machine may not work until it is repaired ("bricked"). It may affect your warranty or service. Companion is not made, approved or supported by MerakiTech. Read [Before you install](#before-you-install) first.

## iPhone and iPad (beta)

[Download iOS Beta 0.5.33 (build 84)](https://github.com/RotaryPumpers/Meraki-Companion/releases/tag/ios-v0.5.33-beta) · [Install and refresh the unsigned IPA](ios/INSTALL.md) · [iPhone and iPad features](docs/FEATURES.md#iphone-and-ipad-beta-0533)

Requires iOS or iPadOS 15 or newer. Use **Care → Machine setup** to install, pair, or remove Companion on a supported Meraki. The iOS beta uses the same machine software as Android Beta 6.3.

<a id="beta-63-set-up-from-your-phone"></a>

## Android Beta 6.3: set up from your phone

[Download Beta 6.3 (build 169)](https://github.com/RotaryPumpers/Meraki-Companion/releases/tag/v0.4.73-beta.6.3)

- **Needs Android 8.0 or newer.** Older phones can't install it.
- **Machine setup needs display 1.1.1-70 and controller 5.1.4.** Setup checks the factory voltage, measured mains and 50 or 60 Hz frequency. The 120 V window is 85–135 V and the 220 V window is 198–254 V. 220 V machines are untested on real hardware; setup asks for confirmation.
- **No computer needed.** Set up, pair and remove Companion on the machine from the app.

**Installed Companion?** Let us know how it went in the [Meraki Companion forum](https://rotarypumpers.com/forums/meraki-companion/):
your machine, your phone, and anything that didn't work. It helps us know who's using it and what to fix next.

### What's new

- Your Year to Date: a story-style recap of your shots, with your persona, shot signature and a shareable card. In Tools, and on Shots during December and January.
- Hints are advice only now. Recipes and quick buttons still apply settings.
- Hints on/off setting.
- Smaller grind suggestions for stepless grinders (quarter and half marks; "close enough" when within 1 s), and decimal grind entry (e.g. 13.25).
- Simpler shot list: icons show whether a recording is complete.
- Messages always show in full (no more cut-off pop-ups).
- Care jobs card and care reminders.
- Meraki+ shot import and live feed (read-only).
- Pending recipe changes that were stuck now clear by themselves.

**Validation:** 397 tests passed, 0 failed, 0 skipped; release lint 0 errors, 147 warnings.

Companion's service for the machine, **beta-0.3.0**, is installed from the phone: **gear › Machine connection › Set up your Meraki**. See the [changelog](CHANGELOG.md) for everything since Beta 5.5.

### Already using Beta 6.2?

Install Beta 6.3 over 6.2; no machine-side update is required. Back up first.

### Already using Beta 5.x?

Open the new APK and choose **Update**. Your shots, recipes and pairing are kept. Make a full backup first (**gear › Backup & restore › Back up everything**).

Your machine keeps its current Companion software (beta-0.2.5), and recording keeps working. The app can't update beta-0.2.5. To manage the machine from the phone from now on, remove Companion once with the [Beta 5.4 Mac kit](https://github.com/RotaryPumpers/Meraki-Companion/releases/tag/v0.4.71-beta.5.4) (menu 7), then choose **Set up your Meraki** in the app.

Meraki+ shot files and its MQTT feed can be read by Companion. This is read-only; it does not pair Companion’s machine service with the Meraki+ display.

## Your Year to Date

Sample recap cards (available with at least 20 complete shots).

<p align="center"><img src="docs/screenshots/recap-intro.webp" width="200" alt="Your Year to Date intro"> <img src="docs/screenshots/recap-dial.webp" width="200" alt="Getting dialed in"> <img src="docs/screenshots/recap-share.webp" width="200" alt="Share card"></p>

## Acknowledgements
**[Meraki+](https://github.com/thomasgrastein/merakitech-plus)** is an
independent, open-source replacement UI for the Meraki display. Its
published protocol and register documentation helped us cross-check
Companion's temperature, pump and water-flow readings. Meraki+ and
Companion are separate projects with different approaches: Meraki+
replaces the stock screen, while Companion runs alongside it. If
you'd rather change the machine's own interface, check it out.

## Beta Test Kit

For owner test results and known limitations, see the **[Beta Test Kit guide](BETA-TEST-KIT.md)**.

> **Older versions:** Beta 5.5 and earlier are superseded by 6.3. The Beta 5.4 Mac kit is kept only to remove beta-0.2.5 from a machine. Beta 5.1 and earlier were built for display 1.1.1-69 and are no longer supported.

## Contents

- [iPhone and iPad beta](#iphone-and-ipad-beta)

- [Beta 6.3](#beta-63-set-up-from-your-phone)
- [Before you install](#before-you-install)
- [Beta Test Kit](#beta-test-kit)
- [Features](#features)
- [Requirements](#requirements)
- [Quick start](#quick-start)
- [Using Companion](#using-companion)
- [Visualizer and Beanconqueror](#visualizer-and-beanconqueror)
- [More screenshots](#more-screenshots)
- [Machine setup and recovery](#machine-setup-and-recovery)
- [Troubleshooting](#troubleshooting)
- [Related development](#related-development)
- [Development and feedback](#development-and-feedback)
- [License](#license)
- [Disclaimer](#disclaimer)

## Features

The tables, screenshots, and menus below describe Android Beta 6.3. For iPhone and iPad, see the [iOS feature reference](docs/FEATURES.md#iphone-and-ipad-beta-0533).

| Area | What you can do |
| --- | --- |
| **Live recording** | Follow grind and brew weight, elapsed time, and calculated cup flow. Save the shot and final yield. |
| **Shot journal** | Review graphs and tasting notes, mark favourites, replay an extraction, and compare recent shots. |
| **Recipes** | Save dose, yield, brew temperature, grind setting, and a target time window. Apply supported settings with an existing compatible machine setup. |
| **Beans and usage** | Track bean bags, roast and opening dates, brand assignments, and measured grind totals. |
| **Backups and sharing** | Back up or import your journal, export selected shots, export shots for Visualizer, and send compatible shots to Beanconqueror. |

See the [full feature reference](docs/FEATURES.md) for details, optional integrations, and limits.

## Requirements

| To do this | You need |
| --- | --- |
| **Build the preview** | Android Studio, Android SDK Platform 35, and a JDK 21 Gradle runtime. See the [build instructions](android/README.md#build). |
| **Run the app** | Android 8.0 or newer for Beta 6.3. iOS or iPadOS 15 or newer for [iOS Beta 0.5.33](ios/INSTALL.md). |
| **Set up the machine** | A 120 V or 220–240 V Meraki with display 1.1.1-70 and controller 5.1.4, on the same home Wi-Fi as the phone. |
| **Record live** | Companion set up on the machine (from the app), and the phone and machine on the same home Wi-Fi. |
| **Apply recipe settings** | A paired machine with the corresponding settings service enabled. |

## Quick start

1. Install the Beta 6.3 APK on your Android phone (Android 8.0 or newer). To build from source, see the [Android build instructions](android/README.md#build).
2. Read [Before you install](#before-you-install).
3. Open **gear › Machine connection › Set up your Meraki**. Setup finds the machine, checks it, saves a backup of the original startup, installs and pairs the phone. The app asks you to accept the risks before it installs.
4. Open **Record** and pull a shot.

Watch it: [Setting up Companion from the phone](docs/videos/Setup-from-phone.mp4) (44 seconds, slow parts sped up).

The recipe library and journal also work without a machine. To try the graphs offline, import a compatible shot or journal file.

## Using Companion

| I want to… | Where to go |
| --- | --- |
| Follow a live shot | **Record** |
| Replay a pull or write tasting notes | **Shots** → open the shot |
| Compare recent pulls | **Shots** → open the recipe comparison |
| Save a recipe for tomorrow | **Recipes** → create or edit a recipe |
| Back up everything or restore from backup | **Gear → Backup & restore** |
| Share recent or selected shots | **Shots → Share shots…** |
| Prepare a private troubleshooting ZIP | **Gear → Help & updates → Send to support** |
| Set up, pair or remove Companion on the machine | **Gear** → **Machine connection** |

## Visualizer and Beanconqueror

Open an eligible complete shot from **Shots** and choose a destination in the shot detail view.

| Destination | What you can do |
| --- | --- |
| **Visualizer** | Save a Visualizer JSON file with the recorded graph and available shot settings. Direct upload is available in developer builds configured with a [registered Visualizer client ID](android/README.md#build). You review and confirm the upload in Companion. |
| **Beanconqueror** | Send the shot directly to the Beanconqueror Android app (8.8.2 or later). Review the transfer and match the bean, grinder, and preparation method before sending. |

See the [Visualizer](docs/FEATURES.md#visualizer) and [Beanconqueror](docs/FEATURES.md#beanconqueror) sections for the data each transfer includes.

<p align="center">
  <a href="docs/screenshots/shot-details.webp"><img src="docs/screenshots/shot-details.webp" height="380" alt="Companion shot details with recorded measurements, weight curve, and sharing buttons"></a>
  <a href="docs/screenshots/visualizer-shot.webp"><img src="docs/screenshots/visualizer-shot.webp" height="380" alt="Visualizer showing the shared shot settings and weight-flow chart"></a>
  <a href="docs/screenshots/beanconqueror-shot-graph.webp"><img src="docs/screenshots/beanconqueror-shot-graph.webp" height="380" alt="Beanconqueror showing the imported brew graph"></a>
</p>

<p align="center"><sub>Companion shot details · Visualizer shot page · Beanconqueror brew graph</sub></p>

See the [Beanconqueror overview](docs/screenshots/beanconqueror-overview.webp) and [imported brew settings](docs/screenshots/beanconqueror-brew-settings.webp) for the same example.

## More screenshots

<p align="center">
  <img src="docs/screenshots/record-ready.webp" width="200" alt="Record, ready to grind, with the recipe card">
  <img src="docs/screenshots/record-brewing.webp" width="200" alt="Record while brewing, with weight and time rings">
  <img src="docs/screenshots/shot-saved.webp" width="200" alt="Shot saved, with taste buttons">
  <img src="docs/screenshots/shots-journal.webp" width="200" alt="Shots with the Dialing in chart">
  <img src="docs/screenshots/recipes.webp" width="200" alt="Recipes with bag photos">
  <img src="docs/screenshots/care.webp" width="200" alt="Care with warm-up, backflush and care jobs">
</p>

<p align="center"><sub>All data in these pictures is made up.</sub></p>

## Before you install

Read this before you set up Companion on your machine. The app shows the same warning and won't install until you accept it.

- **It's independent.** Companion is community software. It is not made, approved or supported by MerakiTech.
- **It changes your machine.** Setup adds a small service and changes how the display starts. It does not change the controller firmware or replace the Meraki display program.
- **Something can go wrong.** A power cut, a dropped connection or a fault in Companion can stop the display from starting. In the worst case the machine may not work until it is repaired ("bricked").
- **Your warranty or service may be affected.** Ask the seller or manufacturer before you install if that matters to you.
- **Compatibility is checked before installation:** display 1.1.1-70, controller 5.1.4, and matching factory voltage, mains voltage and frequency. 220 V machines are early testers.
- **During setup,** keep the machine on and idle and keep Companion open until it finishes.
- **There is a way back,** but no guarantee. A backup of the original startup is saved on the phone before anything changes, and **Remove Companion from the machine** puts it back. The backup lives inside the app, so don't uninstall the app while Companion is on the machine.

## Machine setup and recovery

Everything happens in **gear › Machine connection**:

- **Set up your Meraki** checks the machine (nothing changes), saves a backup of the original startup, installs Companion's service (beta-0.3.0) on the machine and pairs this phone.
- **Remove Companion from the machine** restores the original startup. **Keep recovery** makes a later reinstall quicker. **Remove everything (clean)** leaves no Companion files on the machine. Your shots and recipes stay on the phone.
- **Machine software** shows which version of Companion's service is on the machine. New versions of that service will install from here. Companion never updates Meraki's own firmware or display software.

The owner set up and removed Companion from the phone several times on display 1.1.1-70 (December 2026), including a clean removal and reinstall with the Beta 6.0 and 6.1 test builds. See the [owner test notes](BETA-TEST-KIT.md).

If a step stops, keep the backup and do what the app says. Don't keep retrying. Ask in the [forum](https://rotarypumpers.com/forums/meraki-companion/) first.

## Troubleshooting

**The machine won’t connect.** Wake the machine's screen if it's asleep, and check that the phone and machine are on the same home Wi-Fi. Open **Machine connection** to check the saved address or choose **Pair this phone**.

**The app won't install.** Check that the phone runs Android 8.0 or newer. If Android offers to uninstall the old app first, cancel and ask in the forum: uninstalling deletes your journal and the machine backup.

**I want to try the app without pairing.** The recipe library and local journal work offline. Import a compatible shot file to try the detail graphs and replay.

**I can export for Visualizer, but direct sign-in is unavailable.** Export is available by default. Direct sign-in uses a developer’s own registered client ID. See the [Android build notes](android/README.md#build).

## Related development

- **Home Assistant:** A separate dashboard prototype is in development for live recording, exploring saved shots, and comparing weight curves. It can import compatible Companion recipe backups. The prototype reads machine data and runs separately from this Android preview.
- **MerakiThing:** Companion can optionally sync shots and recipes over a paired local connection. Development of the separate MerakiThing project continues. See the [sync details](docs/FEATURES.md#merakithing-shot-and-recipe-sync).

## Development and feedback

Companion is maintained by Rotary Pumpers with development and testing assistance from [OpenAI Codex](https://github.com/codex).

Start with the [Android build and test notes](android/README.md) and the [changelog](CHANGELOG.md). The owner-tested Pixel build preserved the existing journal, recipes, bags, and measured grind totals during an update, and recorded a new espresso shot. The test notes include emulator checks and optional integration results.

For a GitHub issue, include the Companion version, platform (Android, iPhone, or iPad), OS version, and what you expected to happen. For a live-connection issue, include the machine model and firmware versions if known. Keep pairing credentials and private journal data out of reports.

## Credits

Thanks to **Claude (Anthropic)** for helping investigate the removal failures and review the clean-reinstall test.

## License

Eclipse Paho Java MQTT v3 client 1.2.5 is dual-licensed under EPL-2.0 and EDL-1.0. See [third-party notices](android/Third-Party-Notices/Eclipse-Paho-NOTICE.txt).

Companion’s original source is licensed under the [Mozilla Public License 2.0](LICENSE). Third-party dependencies and fonts retain their own terms.

## Disclaimer

> [!WARNING]
> **Read this before connecting Companion to an espresso machine.** Companion is experimental community software. Installing it changes how your machine's display starts, and a failed install can leave the machine unusable until it is repaired. It can also apply supported recipe settings. Keep the machine’s own controls available and check its settings before brewing. See [Before you install](#before-you-install).

- **Know what this preview includes.** The repository contains the [Android](android/README.md) and [iOS](ios/INSTALL.md#build-the-source) source and build instructions. The app installs and removes Companion's service on the machine itself. The shot journal and recipe library work offline. Read [Before you install](#before-you-install) and [Machine setup and recovery](#machine-setup-and-recovery) first.
- **Know what changes on the machine.** Companion’s optional machine integration adds a background service and makes a reversible startup change. It preserves the original Meraki display executable and MCU firmware. Applying a recipe can change supported settings on a paired machine. Verify the settings on the machine before using them.
- **Respect heat, pressure, and electrical hazards.** Follow the manufacturer’s operating and service instructions. Keep the enclosure closed during ordinary setup and use. If a fault requires internal access, stop and contact a qualified technician.
- **Prepare for data loss or recovery.** Export the journal and recipes you want to keep before changing builds. Keep any machine recovery backup private and available before attempting machine-side changes. Incompatible software, interrupted installs or updates, power cuts, or storage failure can leave the machine unusable until it is repaired. Recovery and data preservation are not guaranteed.
- **Understand the readings.** Shot timing, dose, and yield depend on the readings received. Cup flow is calculated from scale weight. Nominal pressure and pre-infusion settings are not measured pressure curves. Use the graphs as brewing aids and use the manufacturer’s procedures for safety checks.
- **Protect pairing and network access.** Pair only with equipment you own or administer. Use a trusted local network and keep pairing QR codes, keys, and backups private. Keep machine services off the public internet. Review what you share with third-party services, including any tasting notes.
- **Check compatibility after an update.** Android builds, machine firmware, and machine-side services can change independently. Check the [documented test combinations](android/README.md#review-status--december-3-2026) and verify basic operation before relying on live recording or recipe application after an update.
- **Check your warranty and service terms.** Ask the seller or manufacturer how third-party software may affect service for your machine. Describe your setup accurately if you request service. Rights protected by applicable law remain in effect.
- **Independent project and third-party rights.** Rotary Pumpers develops Companion independently of MerakiTech. Product names identify equipment and integrations. The release does not distribute manufacturer firmware. Third-party components retain their own licenses. Follow applicable laws and license terms.
- **Warranty, liability, and support.** The software is provided as is under the [Mozilla Public License 2.0](LICENSE). See sections 6 and 7 for the warranty disclaimer and liability limits. Individual support, future compatibility, and recovery are not guaranteed.
