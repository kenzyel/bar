<div align="center">

<img src="docs/bar-banner.svg" alt="Bar — an interactive island for Android" width="100%" />

<p><strong>Make the edge of your screen more useful.</strong></p>
<p>A customizable native Android overlay for quick controls, everyday utilities, and live device information.</p>

[![Version](https://img.shields.io/badge/v1.6.0-0E1727?style=for-the-badge)](#verification)
![Android](https://img.shields.io/badge/Android%208%2B-3DDC84?style=for-the-badge&logo=android&logoColor=white)
![Kotlin](https://img.shields.io/badge/Kotlin-7F52FF?style=for-the-badge&logo=kotlin&logoColor=white)
[![Tests](https://img.shields.io/badge/105%20tests-passed-22C55E?style=for-the-badge)](#verification)

[Overview](#overview) · [Gallery](#gallery) · [Architecture](#architecture) · [Installation](#installation) · [Licensing](#licensing)

</div>

---

## Overview

Bar Classic brings quick access to useful information and actions into a compact floating island. The v1.6.0 Android interface combines a customizable animated face, media controls, smart sidebar, and everyday utilities with granular settings for gestures, visibility and privacy.

This repository contains Bar's latest feature-rich implementation and Bar-specific additions. It includes portions adapted from the MIT-licensed Tepi project; the original copyright and permission notice remain included.

## Gallery

<div align="center">

<table>
<tr>
<td width="50%" align="center"><img src="docs/screenshots/island-demo.png" width="305" alt="Bar's built-in gesture demo with expanded home panel and focus shortcut"><br><strong>01 · Interactive island</strong><br><sub>Gesture practice and quick access to the home panel.</sub></td>
<td width="50%" align="center"><img src="docs/screenshots/appearance.png" width="305" alt="Bar appearance settings with collapsed and expanded island previews"><br><strong>02 · Appearance</strong><br><sub>Choose your shape, theme, and material.</sub></td>
</tr>
<tr>
<td width="50%" align="center"><img src="docs/screenshots/eyes.png" width="305" alt="Live animated eye calibration settings in Bar"><br><strong>03 · Eye calibration</strong><br><sub>Customize the animation, color, scale and positioning.</sub></td>
<td width="50%" align="center"><img src="docs/screenshots/sidebar.png" width="305" alt="Smart sidebar and app dock settings"><br><strong>04 · Smart sidebar</strong><br><sub>Set the side, reach, color and grid dimensions.</sub></td>
</tr>
<tr>
<td width="50%" align="center"><img src="docs/screenshots/music.png" width="305" alt="Music controls and lyrics settings"><br><strong>05 · Media & lyrics</strong><br><sub>Media behavior, animated eyes and optional lyric lookup.</sub></td>
<td width="50%" align="center"><img src="docs/screenshots/privacy.png" width="305" alt="Automation, notification privacy and quiet-hours settings"><br><strong>06 · Privacy & automation</strong><br><sub>Control notification content and quiet schedules.</sub></td>
</tr>
<tr>
<td width="50%" align="center"><img src="docs/screenshots/simulator.png" width="305" alt="Bar built-in simulator with notification, charging and call events"><br><strong>07 · Event simulator</strong><br><sub>Preview supported events without enabling permissions.</sub></td>
<td width="50%" align="center"><img src="docs/screenshots/tabs.png" width="305" alt="Current eight configurable Bar tabs and gesture settings"><br><strong>08 · Tabs & gestures</strong><br><sub>Arrange the current tabs and configure interactions.</sub></td>
</tr>
</table>

<sub>Actual v1.6.0 Lite Android UI rendered with the project's Robolectric native-graphics tests on API 34 (390×844 px, Indonesian locale). The island image is Bar's own gesture-training demo. Screenshots use isolated test data, not a physical handset or live account.</sub>

</div>

## Feature highlights

| | Capability |
| --- | --- |
| **Interactive island** | Collapsed and expanded modes, animated eyes, camera/center positioning and gestures. |
| **Media and live signals** | Media playback controls, optional lyrics, notification display, battery and charging indicators. |
| **Smart sidebar & Bar Hub** | App dock, quick tools, snippets, voice memos, sleep timer and notification history. |
| **Everyday tools** | Timer, focus, notes, shelf, prayer and wellness reminders. |
| **Privacy and appearance** | Adjustable notification visibility, quiet schedules, profiles, colors, layout and positioning. |

The eight current island tabs are **Home, Music, Shelf, Quick, Timer, Prayer, Notes and Bar Hub**. Features depend on permissions and available device capabilities. Removed tabs and legacy integrations are not part of the advertised feature set.

## Architecture

```mermaid
flowchart LR
    A["Android APIs"] --> B["Device signals"]
    B --> C["Bar overlay"]
    C --> D["Island / sidebar"]
    E["Settings UI"] --> F["Local preferences"]
    F --> C
    D --> G["Local utilities"]
```

| Layer | Implementation |
| --- | --- |
| UI | Native Android views, Kotlin, Canvas-based rendering |
| System integration | Notification listener, media session APIs and Android overlay permissions |
| Configuration | Local preferences, privacy and gesture settings |
| Verification | Gradle, JUnit and Robolectric native graphics |

## Installation

### Requirements

- Android SDK 36 (minimum supported device API 26)
- JDK 17 or 21, Gradle 8.14.3 (wrapper included)

```powershell
git clone https://github.com/kenzyel/bar.git
cd bar
.\gradlew.bat :app:assembleLiteTrial
.\gradlew.bat :app:testLiteDebugUnitTest
```

The debug-signed Lite Trial APK is output at `app/build/outputs/apk/lite/trial/app-lite-trial.apk`.

The trial build has a separate application ID. Check signing and update compatibility before installing it over any existing trial installation. The app requires the appropriate overlay and notification access for device-specific features; permissions are chosen by the user.

## Verification

| Check | Result |
| --- | --- |
| Lite Trial build | ✅ Successful; APK signature verified |
| Lite unit test suite | ✅ 105 passed, 0 failures or skips |
| Native UI visual test rerun | ✅ 3 visual tests passed |
| Original MIT notice in APK | ✅ Byte-for-byte verified |
| Full build and complete lint | ⏳ Uncached ML Kit / AndroidX dependencies |
| Physical device behavior | ⏳ Not verified in this snapshot |

This repository tracks source and documentation only. APKs, build output, keys, local SDK settings, private data and older project versions are excluded.

## Licensing

Bar-specific contributions are covered by the proposed [private license draft](LICENSE), for owner review. Portions adapted from Tepi remain governed by the original MIT license. See the complete [third-party license notice](LICENSES/TEPI-MIT.txt), also bundled in the app's assets. Dependencies remain under their respective licenses.

<div align="center">
<sub>BAR · Muhammad Fadel · Android · v1.6.0</sub>
</div>
