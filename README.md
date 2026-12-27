<div align="center">

# BAR

**A smarter edge for everyday Android.**

Floating utility island | Native Kotlin | Device utilities

![Version](https://img.shields.io/badge/version-1.6.0-222222?style=flat-square)
![Android](https://img.shields.io/badge/Android-8.0%2B-34A853?style=flat-square&logo=android&logoColor=white)
![Kotlin](https://img.shields.io/badge/Kotlin-native-7F52FF?style=flat-square&logo=kotlin&logoColor=white)
![Tests](https://img.shields.io/badge/Lite%20tests-105%20passed-34A853?style=flat-square)

</div>

## Overview

Bar Classic is the feature-rich Android utility overlay, with a compact floating interface and quick access to everyday device actions. This private v1.6.0 source snapshot preserves the existing Bar implementation and incorporates Bar-specific additions and branding. It includes portions adapted from the MIT-licensed Tepi project; the original copyright and permission notice are retained in full.

## Features

| Area | Included in the source |
| --- | --- |
| **Floating island** | Adjustable appearance, camera/center positioning, animated eyes, overlays and gestures. |
| **Media and device** | Media controls, online/lock-screen lyrics options, live activity cards, battery/charging signals and FPS display. |
| **Bar Hub & sidebar** | Resizable side handle, app dock, snippets, notification history, voice memos, sleep timer and flashlight shortcuts. |
| **Productivity** | Countdown, stopwatch, focus, notes, shelf, prayer schedule, hydration and break reminders. |
| **Automation & privacy** | Notification/app filters, optional OTP visibility, quiet hours, profiles, pocket mode, Bluetooth awareness and charging-limit alerts. |
| **Connectivity & settings** | Local desktop pairing, optional calendar, Kulia, Todoist and Notion setup; settings search and backup. |

The active island has eight tabs: Home, Music, Shelf, Quick, Timer, Prayer, Notes and Bar Hub. The home screen exposes 17 settings entries; Accounts and About are additionally reachable from settings search. Features depend on Android permissions, device capabilities and configured integrations. These are source-level findings, not a claim of physical-device or live-service testing.

**Retired features:** Bara, voice-command assistant, digital-assistant role and cloud AI chat are not active in v1.6.0. Some obsolete assistant strings, walkthrough text and an unused local command parser remain in the source; they are not supported features. Voice memo recording is a separate utility.

## Architecture

```mermaid
flowchart LR
    UI["Bar Android interface"] --> Overlay["Floating bar & gesture controls"]
    UI --> Hub["Local utilities"]
    Overlay --> Signals["Android notifications, media & battery"]
    UI --> Settings["Local preferences"]
    Hub --> Adapters["Desktop / calendar integration adapters"]
```

| Variant | Purpose |
| --- | --- |
| Lite | Compact Android application |
| Full | Adds on-device translation via Google ML Kit |
| Trial | Testing build with a separate application ID and debug signer |

## Getting started

Android SDK 36, JDK 17 or 21, Gradle 8.14.3.

```powershell
git clone https://github.com/kenzyel/bar.git
cd bar
.\gradlew.bat :app:assembleLiteTrial :app:testLiteDebugUnitTest
```

Trial APK: `app/build/outputs/apk/lite/trial/app-lite-trial.apk`.

Do not overwrite existing installations or use a release signing key without checking update compatibility. The namespace change affects component identity and may require permissions to be granted again; legacy internal protocol identifiers, preference keys, backup format and third-party endpoints are deliberately preserved where needed for compatibility. The original upstream automatic-update feed remains disabled.

## Validation

| Check | Result |
| --- | --- |
| Lite Trial APK | Built; signature verified |
| Lite unit tests | 105 passed, 0 failed or skipped |
| Original MIT notice in APK | Verified byte-for-byte |
| Full build and complete lint | Not completed: uncached ML Kit / AndroidX dependencies |
| Physical Android device | Not tested for this snapshot |

Only the latest source is tracked. Old Git metadata, APKs, build output, signing keys, local SDK configuration, private data and historical documentation are excluded. Current-version device screenshots are not included until the APK can be tested on a device.

## Licensing and attribution

Bar-specific contributions are covered by the proposed [private license draft](LICENSE), pending owner review. This does not change the rights or permissions for the portions derived from Tepi. The original MIT copyright and permission notice is reproduced in [LICENSES/TEPI-MIT.txt](LICENSES/TEPI-MIT.txt), in the app's About screen, and as an APK asset. Third-party libraries remain under their respective licenses.

---

<div align="center"><sub>Bar Classic · Muhammad Fadel · v1.6.0</sub></div>
