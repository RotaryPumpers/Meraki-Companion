# Meraki Companion changelog

## iPhone and iPad Beta 0.5.33 · build 84 · December 2026

- First public beta for iPhone and iPad. Requires iOS or iPadOS 15 or newer.
- Install, remove, and pair Companion from the app. Uses the same machine software as Android Beta 6.3.
- Live readings and shot recording, recipe and bean library, verified recipe Apply for brew temperature, dose, and yield, and Care history with reminders.
- Optional roast and bag-opened dates on recipes and beans. Record shows the selected recipe’s roast age. JSON exports include the type and date in the filename.
- [Install and refresh the unsigned IPA](ios/INSTALL.md).

## Beta 6.3 · build 169 · December 2026

- Your Year to Date: a story-style recap of your shots, with your persona, shot signature and a shareable card. In Tools, and on Shots during December and January.
- Hints are advice only now. Recipes and quick buttons still apply settings.
- Hints on/off setting.
- Smaller grind suggestions for stepless grinders (quarter and half marks; "close enough" when within 1 s), and decimal grind entry (e.g. 13.25).
- Simpler shot list: icons show whether a recording is complete.
- Messages always show in full (no more cut-off pop-ups).
- Care jobs card and care reminders.
- Meraki+ shot import and live feed (read-only).
- Pending recipe changes that were stuck now clear by themselves.

## Beta 6.2 · build 155 · December 2026

- Ghost shot: your reference shot is drawn as a faint curve behind the shot you're pulling, so you can see if you're running faster or slower. Pick any saved shot with "Use as ghost". A short explanation shows when you turn it on (also in Help).
- Dial-in hints with real numbers: after a shot Companion says what happened and what to change, e.g. "Shot took 32.0 s; target 24–27 s. Set grinder from 12 to 13."
- Apply now shows the exact change before you tap it (e.g. "Apply · Dose 18.0 → 18.2 g"), with Undo. Apply only appears on your newest shot. Grind is always advice only; Companion never changes the grinder.
- Add shot: enter a shot by hand if you forgot to record it.
- Enter dose: if the grind wasn't recorded, type the dose from the machine's screen and Companion uses it for the ratio and hints.
- Boiler and group head temperatures saved with every shot.
- Optional MQTT / Home Assistant live readings (off by default). This adds Android's foreground service permissions, used only when you turn it on.
- Build number shown in About.
- Shot exports are named by date and time (meraki-shot-2026-12-22-0722.json).
- Standard Gradle build: 271 passed, 0 failed, 4 skipped; release lint 0 errors, 132 warnings. Setup, removal and pairing unchanged from Beta 6.1.

## Beta 6.1 · build 146 · December 2026

- Setup now accepts matching 120 V and 220 V machines at 50 or 60 Hz, with display 1.1.1-70 and controller 5.1.4. The measured ranges are 85–135 V and 198–254 V respectively.
- 220 V setup requires confirmation of the early-test warning. It has not been tested on a real 220 V machine.
- The installer checks voltage and frequency on the machine before installing. Existing 120 V owners do not need a machine-side update.

## Beta 6.0 · build 145 · December 2026

**Needs Android 8.0 or newer.** Companion's service on the machine is beta-0.3.0.

### Set up from your phone
- Set up, pair and remove Companion on the machine from the app: **gear › Machine connection**. No computer needed.
- Setup checks the machine first and changes nothing on an unsupported one (US 120 V, display 1.1.1-70, controller 5.1.4 only). It saves a backup of the original startup on the phone before it installs.
- A warning explains the risks before every install. Install stays off until you tick "I understand the risks and want to install".
- Removal offers **Keep recovery** (quicker reinstall) or **Remove everything (clean)**. Shots and recipes stay on the phone.
- **Machine software** shows which version of Companion's service is on the machine. New versions of that service install from there. It never updates Meraki's own firmware or display software. No new version has been published yet, so this hasn't been used on a real machine.

### New look
- **Record:** grinding and brewing inside two rings, copper for weight and green for time, with the recipe's time window shaded. Warm-up shows one big count. After a grind, the settled dose and its graph stay until you brew. In Final drips the clock stops at the shot time.
- **Shot saved:** rate it Sour, Balanced or Bitter, star it, or open the details. Taste and favourite now save while connected.
- **Shots:** Dialing in chart for the selected recipe, a heading for each day, and the same card for every shot. Sort, Share shots and Forum sync are under the search button.
- **Shot details:** ring with the recipe window, weight and flow graphs (water and cup flow on one scale), dose, ratio, grind, first drip, boiler and water in.
- **Recipes:** bag photos, "Your next shot" for the selected recipe and "Recipe preview" for others. Every recipe has its ⋯ menu.
- **Care:** totals, warm-up graph, backflush ring and reminder, descale date, water, and machine history.
- Built for large text: checked at font size 150 % on a 395 × 880 dp screen. Long names fit or end in "…".

### Fixes
- Connection messages on Record wrap onto several lines.
- The rings no longer empty and refill when the screen changes.
- The rings move smoothly between readings for everyone. This no longer depends on the old Record animations switch, which is removed from Advanced.

### Already on Beta 5.x?
Open the APK and choose **Update**. Shots, recipes and pairing are kept. Your machine keeps beta-0.2.5 and recording keeps working. The app can't update beta-0.2.5: to manage the machine from the phone, remove Companion once with the Beta 5.4 Mac kit (menu 7), then use **Set up your Meraki**.

## Beta 5.5 · build 116 · December 15, 2026

- Copper cards, shared gear navigation and grouped Shot details. Taste & favourites shows the comparison when matching favourites exist.
- Backflush programs settle after three idle seconds. High-flow group flushes without a recent grind go to Care.
- Backup & restore contains Back up everything and Restore from backup. Shots has Share shots…. Help & updates has Send to support for one private troubleshooting ZIP.
- Machine side unchanged (beta-0.2.5). Pixel checks passed for group flush history, favourite comparisons, the menus and the support ZIP.


## Beta 5.4 · build 115

Visualizer sign-in passed on Pixel. The machine payload is identical to public Beta 5.3.

Full backup v2 always includes the machine period list and the on/off state of Record animations, including their defaults.

## Beta 5.4 · build 114

The Android build uses Java 21. Android backup and device transfer exclude Companion data. Use Full backup in Companion to move your journal, then pair again on the new phone. The Visualizer redirect URI and the build 112 machine payload are unchanged.

## Beta 5.4 · build 113 (R12), December 14, 2026

- Record keeps a readable chart after saving a shot. The saved weight, time and yield comparison appear in the Brew scale card. A short viewport can scroll.
- The four controls in the recipe card change the next shot. Pre-infusion asks for confirmation. The restore waits for 30 idle seconds after brewing or steaming, with a reconnect fallback. A second shot shows when its override is still active.
- The gear menu groups connections, sharing, backups, help and advanced settings. Recording logs for support are under Help & updates. Manual Secure Link pairing is under Advanced.
- Machine replacement keeps the journal, saves previous periods and restarts shot and grind counters with a 24-hour undo. Pairing a different machine offers the reset.
- Machine health freezes the three curves at Ready, dates the saved trace and marks late connections. The graph uses a fixed 20–130 °C axis. Shot details show boiler temperature at start to one decimal.
- Removing the tank during hot water or a shot marks the entry as interrupted. Flow fault history shows the time, elapsed pour and measured cup weight. Tank removal while idle stays out of the history.
- Full backup v2 carries saved recipes and photos, favourites, bags, usage and previous machine periods, Care settings and histories, the saved heat-up and portable app and integration preferences. The importer also accepts v1. Pair again on a new phone.
- Mac setup gives Remote Access guidance when the selected display refuses the maintenance connection. The machine payload matches build 112.

### Earlier Beta 5.4 changes through build 112

The No water flow alert includes tank and support guidance. Machine health shows the current E1 code. Shot history retains distinct nonzero E1 codes observed during a recording.

Mac setup remembers verified machine addresses and offers manual entry after an empty search. A selected machine gets a 20-second identity check. Setup checks for a recording client before maintenance and pairing and rechecks after Return. Android Disconnect closes the underlying network socket.

The Care card explains when the machine is already hot and saves the latest completed heat-up per machine, including its local date, time to Ready, and three temperature curves.

Water in shows “partial (flow below meter range)” when the cup continues gaining weight during consecutive zero-meter brew samples. The heat-up graph scales its labeled temperature axis to observed values and distinguishes the three sensors by color and stroke.

Added live brew boiler, group head and steam boiler readings, the heat-up graph, Boiler at start, an optional relative pump overlay, no-water-flow warnings and history, and steam and hot-water sessions.

The brew temperature setting follows the stock display convention, r[11] ÷ 10 + 5 °C (830 displays as 88 °C). The measured brew boiler temperature uses r[41] ÷ 10 °C. The Meraki+ register map served as a cross-check for the temperature, pump and water readings.

This history covers the Android app and the separate Mac setup package. Earlier entries are reconstructed milestones from archived release notes, test records, and source snapshots. Versions described as beta, owner test, or developer preview retain those statuses.

## Beta 5.3 · December 4, 2026

- Android 0.4.70 (version code 106) displays inlet water flow in ml/s on live and saved graphs. Shot detail estimates the Water in total in ml. Older shots with inlet readings are supported. Weight-only shots show **Unavailable** for Water in.
- A single zero between nearby positive inlet readings is interpolated for the graph and total. Raw samples are preserved.
- Fixed the Android crash when opening **Scan pairing code**.
- Mac setup displays the pairing helper’s stop reason and directs owners running beta-0.2.4 to update through **1 Install** before pairing.

## Beta 5.2.1 · December 3, 2026

- Care logs an observed backflush if the recording connection ends before the cleaning signal settles.
- Automatic backflush entries count program runs. Pump pulses within the 90-second settling window are grouped, and reconnecting in the same run does not add a second entry.
- Record shows **Waking your machine…** during automatic retries while waiting for live readings.
- Fixed a launch crash when Android required network-state permission for the background update check.

- Journal import accepts weight-only MerakiThing shots from the phone and Pi. It skips malformed or already saved shots and reports how many it imported and skipped.
- Shots → Share shots… offers **Choose shots…** with newest shots first. Shot details also offers **Export this shot**.

- Android 0.4.69, version code 103. Uses the Beta 5.2 release signing certificate and the same machine payload.

## Beta 5.2 · December 3, 2026

Withdrawn — crashes on a fresh install; replaced by 5.2.1.

- Added Meraki display 1.1.1-70 support. The machine installer targets 1.1.1-70. The recorder and Android app also recognize 1.1.1-69 with an existing compatible setup.
- Added Mac setup progress for machine discovery, payload staging, backup verification, startup selection, and removal. Setup reports when it cannot confirm a startup change.
- Added owner instructions for installation, pairing, and removal. Included the signed Android 0.4.68 APK (version code 100) and native recipe-controller source.
- Added the Updates screen and optional release notices. Record distinguishes a removed tank from low water. Connection retries cover temporary failures while Wi-Fi comes up. Recipe verification retries read-only pre-infusion queries while the saved setting settles.
- Owner testing on 1.1.1-70 confirmed install, restart, pairing, a shot saved with duration, weight and curve, recipe application, Home appearance, removal, and reinstall. The backflush check was partial.

### Planned for 5.2.1

- Record backflushes when a session ends early and count program runs instead of pump pulses. In Beta 5.2, check Care history and use **Backflush → Mark Done** to log a missing entry.
- Show **Waking your machine…** during connection retries after startup. Beta 5.2 already retries temporary failures while Wi-Fi comes back.

## Android app

### 0.4.60 — Recipe Sync Developer Preview

- Extended MerakiThing journal sync to exchange recipe library changes. Companion accepts the local address from the MerakiThing pairing QR and preserves the selected recipe when it is updated by sync.
- Prepared a Secure Link-only source snapshot. Removed bundled owner addresses, recordings, legacy recorder material, and the bundled Visualizer OAuth registration. Visualizer JSON export works with the default configuration. Direct sign-in and upload require a developer's registered client ID.
- Added the Companion cup logo, the Android launcher and startup artwork, the feature reference, and the MPL 2.0 source license. The reviewed dose, brew, and steam animations and their companion HTML are included. The low-water warning is shown as text.
- **Verification.** The earlier preview passed 61 host checks. On the Android emulator, journal import, short-event filtering, and playback passed. A local MerakiThing 0.20.0 service exchanged shots and recipes in both directions and a repeated sync produced no duplicate records. The emulator transport check used a synthetic pairing record.
- **RC1 on Pixel.** A privately signed test build installed in place and opened successfully. The existing journal, recipe library, bean bags, and measured grind totals were preserved. On first launch, the usage ledger counted one existing MerakiThing shot without adding a duplicate journal entry.
- **Live recording and repeat sync.** The owner recorded a new shot in Companion and synced it to MerakiThing on the Pi. The shot arrived with its details. A second sync left one copy of the shot.
- **Recipe and return sync.** The owner confirmed a recipe-library change reached MerakiThing and a shot edit made on MerakiThing synced back to Companion.
- **QR re-pairing.** The owner confirmed the **Pair again** QR flow on the Pixel and MerakiThing. A recipe edited in Companion synced successfully afterward.

### 0.4.59 — MerakiThing journal sync

- Added Companion-initiated shot journal sync with MerakiThing over a paired local connection. The journal exchange includes shot data and supported tasting metadata.
- **Verification.** The owner confirmed a sync between a Pixel and MerakiThing 0.16.0 on the Pi. Repeat sync and a return edit on those devices remained separate checks.

### 0.4.58 — Brand corrections

- Added brand assignment for a single shot, selected shots, or an entire month. Whole-month assignment defaults to unassigned entries, with confirmation required to replace an existing label.
- Corrections can include linked and standalone measured grinds. The recorded dates and weights, bag observations, and lifetime counts are preserved.
- Brand corrections survive restart, backfill, and backup restoration and can be included with new shot exports.
- **Verification.** Host checks covered assignment, usage, and export. Emulator checks covered assigning a whole month, selected shots, and one shot while preserving measured totals.

### 0.4.57 — Graphite

- Updated the app palette to graphite, charcoal, soft white, sage, and peach. The recipe's product photo and machine Home appearance remain user-selectable.

### 0.4.56 — Beanconqueror name matching

- Added editable bean, grinder, and preparation-method names to the transfer review. Companion remembers the exact names for later transfers so Beanconqueror can match existing entries.
- **Verification.** The owner confirmed a complete-shot import reused an existing bean and grinder. Host checks and a decoder/importer simulation also passed. Beanconqueror's custom graph scaling and native flow summary remained limitations.

### 0.4.55 — Direct Beanconqueror transfer

- Added a dedicated shot-detail action for sending a complete shot to Beanconqueror 8.8.2. The transfer includes the sampled weight curve, calculated cup flow, brew settings, and optional tasting notes.
- Added a transfer review and a warning before sending the same shot again.

### 0.4.54 — Bag details and monthly totals

- Added separate brand, roast date, and opening date fields to bag editing.
- Added month-by-month usage totals in the phone's time zone. The monthly view includes measured standalone grinds and groups entries without an assigned brand as **Unknown brand**. Lifetime totals remain available.

### 0.4.53 — Recent-shot comparison

- Added a recipe comparison that overlays weight curves from up to ten matching shots. Tap a shot to isolate its curve. The list shows saved brew time and measured grind weight where available.
- Reduced repeated Record-screen refreshes. Evaluation of the separate recorder transport trial was still pending on hardware.

### 0.4.52 — Recent-shot export

- Added a **Last 10 shots** JSON export alongside the full journal backup.

### 0.4.50–0.4.51 — Record animations and layout

- Added optional dosing cup, brew cup, and steam animations under Record settings. They start disabled and follow the activity shown on the Record screen.
- Refined the Record layout around the live scale, timer, progress, and weight and cup-flow graphs.
- **Verification.** For 0.4.50, the APK built and the animations and Record states passed portrait and landscape emulator checks.

### 0.4.47–0.4.49 — Live Record screen

- Introduced a compact live view with scale weight, brew timer, progress, calculated cup flow, recipe targets, and clearly marked offline and stale-data states. Compatible favourite shots and a recipe's time window can appear on the chart.
- Put recipe application and one-shot adjustments within reach of Record. The app checks for fresh machine data and idle state before applying settings.
- **Verification.** The 0.4.47 build passed presentation, recording, and export regressions. Both orientations were exercised with synthetic UI data.

### 0.4.46 — Recipe and bag tracking

- Added shared bag tracking to recipes and attached bag context to saved shots. Recipe backups include bag information and referenced product photos.

### 0.4.45 — Automatic tare handling

- Improved brew-start handling around automatic scale tare. The recorder waits for the scale to settle before using readings for the shot curve.
- **Verification.** Regression cases covered tare starts, connecting mid-brew, recovery for subsequent shots, and timing in graphs and exports.

### 0.4.43–0.4.44 — Recipe backgrounds

- Added recipe-specific Record card backgrounds that can use the recipe's Home color or a chosen product photo. Added background controls to the recipe editor.

### 0.4.42 — Cup flow and first detected drip

- Expanded shot analysis with scale-derived cup flow and an estimate of the first detected drip. Chart and export validation checked that both use the same calculated flow.

### 0.4.40 — QR pairing

- Added in-app QR scanning for Secure Link pairing and a confirmation step before replacing the existing connection.

### 0.4.38 — Visualizer sharing

- Focused the sharing screen on Visualizer, with browser sign-in, manual confirmation, optional tasting notes, receipt reuse, and Visualizer JSON export.
- **Verification.** Build, emulator, export, sign-in, receipt, and uncertain-upload checks passed.

### 0.4.18 — Usage coverage

- Split shot and measured-grind coverage so each count has its own start date. Coffee-ground weight uses measured grinder records.

### 0.4.5–0.4.9 — Early Android milestones

- Improved Secure Link pairing and recovery. Added journal search, filters, sort order, and recipe search and duplication.
- Introduced a dedicated shot-details view with cup-flow analysis, favourite comparisons, tasting notes, and clearer replay controls.
- Added a durable usage ledger and kept short events available in their own journal filter.

## Mac setup package

### 0.5.0 — Owner Test

- Added a single Mac setup window for staged machine-side installation, private backup verification, activation confirmation, pairing, and post-restart checks.
- Bundled Android 0.4.41 in this historical owner-test package. The setup and Android version numbers track separate products.
- **Verification.** Installer, removal, backup, and recovery paths were exercised in simulation. Live acceptance of the new 0.5.0 automation remained pending. Earlier 0.4.0 live pairing was confirmed.
