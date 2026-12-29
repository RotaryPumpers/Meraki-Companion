# Meraki Companion Android Beta Test Kit

**Beta 6.3, build 169** for Meraki display 1.1.1-70. [Download build 169](https://github.com/RotaryPumpers/Meraki-Companion/releases/tag/v0.4.73-beta.6.3).

> [!CAUTION]
> Installing Companion on your machine is at your own risk. It can leave the machine unusable until it is repaired. Read [Before you install](README.md#before-you-install).

The Meraki display has an open service port with no password. Put the machine on a separate guest or IoT Wi-Fi network if your router supports it.

For iPhone and iPad, use the [iOS beta install guide](ios/INSTALL.md).

## Who it's for
- An Android phone with **Android 8.0 or newer**
- A 120 V or 220–240 V Meraki with controller firmware **5.1.4** and display software **1.1.1-70**. Setup checks 50 or 60 Hz and measured mains of 85–135 V or 198–254 V respectively. 220 V setup is untested on a real machine and requires confirmation.
- The phone and the machine on the same home Wi-Fi

## What setup does
Everything is in **gear › Machine connection** in the app.
1. **Set up your Meraki.** Finds the machine and checks it (nothing changes). Shows the risks and waits for you to accept them. Saves a backup of the original startup on the phone, installs Companion's service (beta-0.3.0) on the machine, and pairs the phone.
2. **Record.** Connects and shows live readings.
3. **Remove Companion from the machine,** at any time. Restores the original startup. Choose **Keep recovery** or **Remove everything (clean)**.

## Updating from Beta 6.2
Install the new APK over Beta 6.2 after making a full backup. No machine-side update is needed.

## Updating from Beta 5.x
Open the new APK on your phone and choose **Update**. Make a full backup first. Your journal, recipes and pairing are kept, and recording keeps working with the Companion service already on your machine (beta-0.2.5).

The app can't update beta-0.2.5. To move the machine to beta-0.3.0, remove Companion once with the [Beta 5.4 Mac kit](https://github.com/RotaryPumpers/Meraki-Companion/releases/tag/v0.4.71-beta.5.4) (menu 7), then use **Set up your Meraki** in the app.

## Owner testing on 1.1.1-70, December 2026
Tested on one US 120 V Meraki (controller 5.1.4) with the owner's Android phone.
- Clean removal and fresh install from the phone, several times. After a clean removal, only the stock files were left on the machine.
- On the Beta 6.1 test build: clean removal, then install, both from the app, with no problems. It connected, showed live readings and recorded a normal shot.
- Shots recorded and saved with time, weight, dose and curve.

## Known limitations
- Tested on one 120 V machine and one phone. 220 V machines and other phones are untested. Setup refuses unsupported display, controller or electrical readings.
- **Update machine software** updates Companion's service on the machine, never Meraki's own firmware. It hasn't been used yet, because no new version of that service has been published.
- The machine backup is stored inside the app. Uninstalling the app deletes it. Remove Companion from the machine before you uninstall the app.
- Companion and Meraki+ cannot run at the same time yet.

## Older kits
- **Beta 5.4 Mac kit:** kept only to remove beta-0.2.5 from a machine.
- **Beta 5.2:** withdrawn. **Beta 5.1 and earlier:** built for display 1.1.1-69 only.

## Credits
Thanks to Claude (Anthropic) for help investigating removal failures, reviewing release kits, and writing the Beta 6.0 screens.
