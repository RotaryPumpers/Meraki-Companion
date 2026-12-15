# Meraki Companion Beta Test Kit

The Meraki display has an open service port with no password. Put the machine on a separate guest or IoT Wi-Fi network if your router supports it.

**Beta 5.5, build 116** for Meraki display 1.1.1-70.

[Download build 116](https://github.com/RotaryPumpers/Meraki-Companion-Preview/releases/tag/v0.4.71-beta.5.5). Build 116 contains the Android app. The Mac setup ZIP is on the [Beta 5.4 release](https://github.com/RotaryPumpers/Meraki-Companion-Preview/releases/tag/v0.4.71-beta.5.4).

**Already running a public Beta 5.x setup?** Install the new APK over the old one; no Mac setup needed. Your shots, recipes and pairing are kept. Companion and Meraki+ cannot run at the same time yet.

## Who it's for
- US 110 V Meraki with controller firmware **5.1.4** and display software **1.1.1-70**
- A Mac and an Android phone on the same home network as the machine

## What setup does
1. **Check compatibility** (menu 6). Changes nothing.
2. **Install** (menu 1). Saves a verified recovery backup on your Mac, then restarts the machine for you.
3. **Pair your phone** (menu 2). Scan the QR code in Companion and wait for READY.
4. **Remove Companion** (menu 7) at any time. Restores the original Meraki startup.

## Update an existing public installation

Open the new APK on your phone and choose **Update**. You keep your journal, machine installation and pairing. No Mac setup is needed.

If you installed with the 5.2 Owner Test kit, run the Mac setup from the [Beta 5.4 release](https://github.com/RotaryPumpers/Meraki-Companion-Preview/releases/tag/v0.4.71-beta.5.4) and choose **1 Install** to update the machine, then **2 Pair phone**.

## Beta 5.4 Mac kit files

- `Mac/`
- `SHA256SUMS`
- `START-HERE.md`
- `Source/`
- `Start-Setup.command`
- `VERIFY.json`
- `machine/`
- `phone/`
- `validation/`

Android 0.4.71-beta.5.5 (version code 116).

## Phone checks for build 116

Build 116 passed Pixel checks for group flushes in Care, favourite comparisons, the gear menus and the support ZIP. For support, attach the ZIP from **gear › Help & updates › Send to support**. Machine side unchanged (beta-0.2.5).

## Owner testing on 1.1.1-70 — December 2–3, 2026
Tested on one US 110 V Meraki (MCU 5.1.4) and a Pixel 8 Pro.
- Clean install to READY on the phone: about 4 minutes. Machine back after each automatic restart in under 25 seconds.
- Shots recorded and saved with time, weight and curve.
- Recipes applied dose, yield, temperature and pre-infusion, plus Home color and name.
- Water-tank-removed detection; backflush no longer disconnects Companion or saves as a shot.
- Removal restored the original startup with no Companion files left; reinstall worked.
- A full 139-shot journal backup imported completely (5.2.1).

## Known limitations
- The Mac launcher isn't notarized. The first time, macOS may block it; see START-HERE for how to open it.
- Tested on one machine and one phone. Other voltages, firmware and phones are untested.
- Machines still on display 1.1.1-69: Beta 5.5 setup requires 1.1.1-70. Update the machine to 1.1.1-70 first.

## Older kits
- **Beta 5.2:** withdrawn, it crashes on a fresh install. Use Beta 5.5.
- **Beta 5.1 and earlier:** pulled or superseded, built for display 1.1.1-69 only.

## Credits
Thanks to Claude (Anthropic) for help investigating removal failures, reviewing release kits, and testing support.
