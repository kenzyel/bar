<div align="center">

# BAR

**A smarter edge for everyday Android.**

Floating utility island · Native Kotlin · AI-assisted tools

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
| **Floating island** | Custom appearance and positioning, animated eyes, overlay controls and status indicators. |
| **Media and device** | Music controls, lyrics integration, live activity indicators, charging and battery information. |
| **Bar Hub** | Timer, focus, notes, shelf, app dock, shortcuts and side gestures. |
| **Bara** | Local commands, voice entry, optional external AI-provider integrations. |
| **Automation & privacy** | Preferences, notification filters, quiet time, profiles and device permissions. |
| **Connectivity** | Desktop pairing and optional calendar integration. |

These are implemented features in the existing source, not a claim of physical-device or live-service testing.

## Architecture

```mermaid
flowchart LR
    UI["Bar Android interface"] --> Overlay["Floating bar & gesture controls"]
    UI --> Hub["Local utilities / Bara"]
    Overlay --> Signals["Android notifications, media & battery"]
    UI --> Settings["Local preferences"]
    Hub --> Adapters["Optional provider / desktop / calendar adapters"]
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
