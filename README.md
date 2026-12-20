<div align="center">

# LivingPet

**An AMOLED Liquid Glass companion & Stark Hologram widget ecosystem for Android.**

[![Latest Release](https://img.shields.io/github/v/release/alwayspossible0-pixal/LivingPet?include_prereleases&style=flat-square&color=00E5FF)](https://github.com/alwayspossible0-pixal/LivingPet/releases)
[![License: GPL v3](https://img.shields.io/badge/License-GPLv3-blue.svg?style=flat-square)](LICENSE)
[![Platform](https://img.shields.io/badge/Android-ARM64-3DDC84?style=flat-square&logo=android&logoColor=white)](https://github.com/alwayspossible0-pixal/LivingPet/releases)
[![Kotlin](https://img.shields.io/badge/Kotlin-99%25-7F52FF?style=flat-square&logo=kotlin&logoColor=white)](app/src/main/java)

</div>

---

## Why LivingPet?

Most Android pet widgets are static GIFs that drain battery and break across launchers. LivingPet started as an experiment to build a reactive, hardware-aware home screen companion that actually looks native on AMOLED panels—combining custom 5-layer neon rendering, 3D Stark holograms, and an optional offline AI brain that runs completely on-device.

It works out of the box on **non-rooted** devices, with optional hardware telemetry hooks if your device is rooted.

## Key Features

- **5 Synchronized Widgets:** `3x2 Habitat`, `2x2 Transparent`, `3x3 Transparent`, `6x5 Showcase`, and `6x6 Auto-Resize`—all driven by a single shared state bus.
- **Custom Rendering Engine:** 5-layer Neon-Tube painter, 3D Stark Holograms, Iron Man Full Suits, custom photo importer, and 550+ built-in themes.
- **Offline AI (Cactus Needle-3):** Runs locally under LivingPet's own app UID with strict PID-file lifecycle isolation (no root required, no stray background processes).
- **Flexible Cloud Routing:** Bring your own Gemini or Groq API keys for extended reasoning, with automatic local fallback when offline.
- **Real-Time Telemetry:** Instant plug/unplug battery reactions, thermal state monitoring, and an in-app filtered logcat console.

## Rooted vs. Non-Rooted

| Feature | Non-Rooted (Default) | Rooted (Optional) |
| :--- | :---: | :---: |
| All 5 Widgets, Themes & Holograms | Yes | Yes |
| Offline Cactus AI Daemon | Yes | Yes |
| Cloud AI (Gemini / Groq) | Yes | Yes |
| Battery & Thermal Reactions | Standard API | Direct `sysfs` Telemetry |

## Installation

1. Grab the latest signed ARM64 APK from the [Releases](https://github.com/alwayspossible0-pixal/LivingPet/releases) page.
2. Install the APK and open **LivingPet** to configure your theme or widget style.
3. Long-press your home screen -> **Widgets** -> pick any of the 5 LivingPet layouts.

*(Optional)* Verify your download against `SHA256SUMS.txt` attached to every release.

## Building Locally

    git clone https://github.com/alwayspossible0-pixal/LivingPet.git
    cd LivingPet
    ./gradlew assembleDebug

For architecture deep-dives (widget sync pipeline, Cactus PID controller, and state bus), see [`docs/ARCHITECTURE.md`](docs/ARCHITECTURE.md).

## License

LivingPet is dual-licensed under the **GNU General Public License v3.0 (GPL-3.0)** for open-source use, and a commercial license for proprietary integrations. See [`LICENSE`](LICENSE) for details.

---

<div align="center">
Built by <b>Always Possible</b>
</div>
