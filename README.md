<div id="top"></div>

<!-- PROJECT SHIELDS -->
[![License][license-shield]][license-url]
[![Status][status-shield]][status-url]
[![Android][android-shield]][android-url]

<!-- PROJECT LOGO -->
<br />
<div align="center">
  <a href="https://github.com/quvis34/OpenCards">
    <img src="images/logo.png" alt="OpenCards icon" width="120" height="120">
  </a>

  <h1 align="center">OpenCards</h1>

  <p align="center">
    NFC UID emulator for rooted Android devices
    <br />
    <a href="https://github.com/quvis34/OpenCards/issues">Report a bug</a>
    ·
    <a href="https://github.com/quvis34/OpenCards/issues">Request a feature</a>
  </p>
</div>

## About

[<img src="images/screenshots/Screenshot_OpenCards_Menu.png"
alt="Card list"
height="350">](images/screenshots/Screenshot_OpenCards_Menu.png)
[<img src="images/screenshots/Screenshot_OpenCards_AddCard.png"
alt="Add card"
height="350">](images/screenshots/Screenshot_OpenCards_AddCard.png)
[<img src="images/screenshots/Screenshot_OpenCards_Settings.png"
alt="Settings"
height="350">](images/screenshots/Screenshot_OpenCards_Settings.png)
[<img src="images/screenshots/Screenshot_OpenCards_Edit.png"
alt="Edit card"
height="350">](images/screenshots/Screenshot_OpenCards_Edit.png)

OpenCards is a small Android NFC UID emulator for rooted devices. It stores card UIDs, writes the selected one to the NFC controller through raw NCI commands, and can read the UID that is currently active. It supports 4-, 7-, and 10-byte UIDs and is intended for access-control experiments and hardware you control.

- Store, edit, reorder, import, and export cards.
- Add a card in one dialog: enter the UID manually or scan an NFC tag.
- Work completely offline; the app does not request internet access.
- Apply or reset a UID with one tap; read the active UID.
- Disable emulation automatically after a timeout.
- Show an optional persistent notification with a disable action.
- Use the Quick Settings tile, launcher shortcuts, and Quick Access Wallet.
- Hide UIDs in the app, notifications, logs, and wallet.
- Emulate while the screen is off with an Xposed module.
- Switch themes and languages, view logs, and copy device info.

## Usage

1. Open the app.
2. Grant the root request.
3. Add a card via the three-dot menu (top-right).
4. Tap the checkmark button to activate the card (again to deactivate).

For screen-off emulation, install a compatible Xposed framework, enable the OpenCards module for `com.android.nfc`, then enable the setting in the app.

## Requirements

- Android 8.0+
- Root access (Magisk, KernelSU, or APatch)
- NFC controller that accepts raw NCI commands
- Xposed framework for screen-off emulation
- JDK 17 and Android SDK 35 to build

## Installation

### Installation (Binary)

Download APK directly from the [releases page](https://github.com/quvis34/OpenCards/releases).

> You can install this app through [Obtainium](https://github.com/ImranR98/Obtainium) for automatic updates.

### Installation (Source)

Build a debug APK:

```bash
./gradlew assembleDebug
```

APK output: `app/build/outputs/apk/debug/`.

Build a signed release APK:

```bash
export OPENCARDS_KEYSTORE=/path/to/release.jks
export OPENCARDS_KEYSTORE_PASSWORD=...
export OPENCARDS_KEY_ALIAS=...
export OPENCARDS_KEY_PASSWORD=...
./gradlew assembleRelease
```

Release APK output: `app/build/outputs/apk/release/`.

The NFC helper (`nci.dex`) is built from `tools/nci/Nci.java` during the build.

## Disclaimer

- Requires a rooted device.
- Not a payment app. Does not emulate a secure element, bank card, or payment protocol.
- Use only on devices and systems you own or are authorized to test.

## License

GNU AGPL v3.0 or later. See [LICENSE](LICENSE).

<!-- MARKDOWN LINKS & IMAGES -->
[license-shield]: https://img.shields.io/badge/License-AGPL--3.0--or--later-blue.svg?style=for-the-badge
[license-url]: LICENSE
[status-shield]: https://img.shields.io/badge/Status-Beta-orange.svg?style=for-the-badge
[status-url]: #about
[android-shield]: https://img.shields.io/badge/Android-8.0%2B-green.svg?style=for-the-badge&logo=android&logoColor=white
[android-url]: https://developer.android.com
