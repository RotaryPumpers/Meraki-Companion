# Install Companion on iPhone or iPad

Companion Beta 0.5.33 (build 84) requires iOS or iPadOS 15 or newer. Download the unsigned IPA and its checksum from the [iPhone and iPad beta release](https://github.com/RotaryPumpers/Meraki-Companion/releases/tag/ios-v0.5.33-beta).

On a Mac, run the following in the download folder to check the IPA before signing. On Windows, you can compare the release checksum with the output of PowerShell's `Get-FileHash -Algorithm SHA256`.

```sh
shasum -a 256 -c Companion-iOS-0.5.33-Build.84-Unsigned.ipa.sha256
```

## Sideloadly (recommended)

1. Install Sideloadly on your Mac or Windows computer. Connect your unlocked iPhone or iPad by USB and trust the computer when prompted. [Sideloadly downloads and requirements](https://sideloadly.io/)
2. Open Sideloadly, select your device, add the downloaded IPA, and enter your own Apple ID. Start the install and complete Apple sign-in in Sideloadly.
3. If prompted, trust your developer profile under **Settings → General → VPN & Device Management**. On iOS or iPadOS 16 or newer, enable **Developer Mode** when required. [Apple’s Developer Mode instructions](https://developer.apple.com/documentation/xcode/enabling-developer-mode-on-a-device/)

## AltStore Classic and AltServer

1. Install AltServer on your computer and use it to install AltStore Classic on your unlocked iPhone or iPad with your own Apple ID. [Mac instructions](https://faq.altstore.io/altstore-classic/how-to-install-altstore-macos) · [Windows instructions](https://faq.altstore.io/altstore-classic/how-to-install-altstore-windows)
2. Save the downloaded IPA to Files on your device. In AltStore, open **My Apps**, tap **+**, and select the IPA. Keep AltServer running while the device is connected by USB or on the same Wi-Fi. [AltServer connection and refresh](https://faq.altstore.io/altstore-classic/altserver)

## Refresh signing and keep your journal

With a free Apple ID, re-sign Companion every seven days. Sideloadly can enroll the app for automatic refresh. In AltStore, use **My Apps → Refresh All** while AltServer is reachable, or use background refresh. Keep the same signing account and app identity and refresh or reinstall over the existing copy so its journal stays on the device. Before changing signing setups, export a backup from **Care → Backup & household sharing**. Deleting the app deletes its local data. [Sideloadly refresh FAQ](https://sideloadly.io/faq/) · [AltStore refresh guide](https://faq.altstore.io/altstore-classic/your-altstore)

To set up, pair, or remove Companion on a supported Meraki, open **Care → Machine setup**. Read the [machine setup precautions](../README.md#before-you-install) first.

## Build the source

Open the iOS project with Xcode, or build from this directory with the command below. It produces the unsigned Release app bundle. Use your own development team and signing configuration to install a development build.

```sh
xcodebuild -project 'Companion for Meraki Espresso.xcodeproj' \
  -scheme 'Companion for Meraki Espresso' -configuration Release \
  -sdk iphoneos -destination 'generic/platform=iOS' ARCHS=arm64 \
  IPHONEOS_DEPLOYMENT_TARGET=15.0 MARKETING_VERSION=0.5.33 CURRENT_PROJECT_VERSION=84 \
  CODE_SIGNING_ALLOWED=NO ENABLE_DEBUG_DYLIB=NO \
  'INFOPLIST_KEY_NSLocalNetworkUsageDescription=Connect to your Meraki Espresso machine.' \
  'SWIFT_ACTIVE_COMPILATION_CONDITIONS=$(inherited) COMPANION_MACHINE_MAINTENANCE' \
  'OTHER_LDFLAGS=$(inherited) -lz' build
```
