<div align="center">

# LivingPet

**A Material 3 soft-glass Android companion & live home-screen widget ecosystem for everyday phones.**

[![License: GPL v3](https://img.shields.io/badge/License-GPLv3-blue.svg?style=flat-square)](LICENSE)
[![Platform](https://img.shields.io/badge/Android-ARM64-3DDC84?style=flat-square&logo=android&logoColor=white)](https://github.com/alwayspossible0-pixal/LivingPet/releases)
[![Kotlin](https://img.shields.io/badge/Kotlin-Android%20Jetpack%20Compose-7F52FF?style=flat-square&logo=kotlin&logoColor=white)](docs/ARCHITECTURE.md)

</div>

---

## Screenshots

<table>
  <tr>
    <td width="50%" align="center">
      <img src="assets/screenshots/home.png" alt="LivingPet Home Preview and Mood Status" width="100%" />
      <br />
      <sub><b>Home &amp; Live Mood</b> — Interactive pet preview, battery sync, and one-tap controls</sub>
    </td>
    <td width="50%" align="center">
      <img src="assets/screenshots/widgets.png" alt="LivingPet Synchronized Home Screen Widgets" width="100%" />
      <br />
      <sub><b>Synchronized Widgets</b> — Transparent &amp; habitat widgets from 2x2 up to 6x6 Auto-Resize</sub>
    </td>
  </tr>
  <tr>
    <td width="50%" align="center">
      <img src="assets/screenshots/updates.png" alt="LivingPet BYOK Settings and In-App OTA Updater" width="100%" />
      <br />
      <sub><b>BYOK Keys &amp; In-App Updates</b> — Local encrypted keys &amp; SHA-256 verified OTA releases</sub>
    </td>
    <td width="50%" align="center">
      <b>Works Out of the Box on Any Phone</b>
      <br /><br />
      <sub>Android 12+ (<code>arm64-v8a</code>) · Non-rooted first · Optional root enhancements · Zero hardcoded API keys · Offline fallback included</sub>
    </td>
  </tr>
</table>

---

## Built for Everyday Android Users

Most home-screen pet widgets are static GIF loops that ignore battery drain and break across launchers. **LivingPet** (`com.alwayspossible.livingpet`) brings a reactive, hardware-aware companion to standard **non-rooted Android 12+ (`arm64-v8a`)** devices right out of the box—complete with a clean Material 3 soft-glass UI, live battery & charging reactions, and optional rooted enhancements tucked cleanly away in **Settings -> Advanced**.

### Key Features

- **3-Step First Run & Instant Setup:** Guided onboarding (*Welcome -> Pick Starter Pet -> Pin Widget*) with clear manual launcher steps if your launcher does not support auto-pinning.
- **5 Synchronized Widgets + Floating Mode:** `3x2 Habitat`, `2x2 Transparent`, `3x3 Transparent`, `6x5 Showcase`, and `6x6 Auto-Resize`, all synced to live battery, charging, thermal state, and tap reactions (`Pat`, `Poke`, `Feed`).
- **550+ Built-In Themes & Photo Importer:** Neon creatures, hero armor suits, 3D hologram themes, and a Photo-to-Widget FX importer—no account required.
- **Manual In-App BYOK AI (Zero Hardcoded Keys):** Optionally enter your own **Gemini** or **Groq** API key inside **Settings** with show/hide, **Test**, and **Clear** controls. Keys are encrypted locally via Android `KeystoreSecretBox` and never leave your device except to call your chosen API endpoint.
- **Built-In GitHub Releases Updater (`arm64`):** Check for updates inside the app (`Stable Only` default or optional pre-releases), inspect release notes, verify `SHA256SUMS.txt` automatically, and install updates in one tap.

---

## 30-Second Install & Widget Setup

1. Download the signed `*-arm64.apk` from the [**Releases**](https://github.com/alwayspossible0-pixal/LivingPet/releases) page *(or verify `SHA256SUMS.txt` attached to every release)*.
2. Install and open **LivingPet**, choose your starter pet in onboarding, and tap **Pin Widget** *(or long-press your Home Screen -> **Widgets** -> **Living Pet**)*.
3. *(Optional)* Open **Settings -> AI Keys (BYOK)** to paste and test your own Gemini/Groq key—or leave it blank to run purely with local animations.

---

## Non-Rooted vs. Rooted Compatibility

| Capability | Non-Rooted (Default) | Rooted (Optional under Advanced) |
| :--- | :---: | :---: |
| All 5 Widgets, 550+ Themes & Photo FX | Yes | Yes |
| Battery, Charging & Thermal Reactions | Standard Android APIs | Optional `sysfs` telemetry (`Settings -> Advanced`) |
| Manual In-App BYOK AI (Gemini / Groq) | Yes (Keystore encrypted) | Yes (Keystore encrypted) |
| GitHub Releases `arm64` OTA + SHA-256 Check | Yes | Yes |
| Optional Local Offline Engine | App-UID Sandbox | App-UID Sandbox |

---

## Advanced / Architecture

Power-user diagnostics, optional root `sysfs` telemetry toggles, and local offline Cactus Needle-3 daemon controls are hidden by default inside **Settings -> Advanced** so everyday users get a clean experience.

- **Architecture Deep Dive:** See [`docs/ARCHITECTURE.md`](docs/ARCHITECTURE.md) for the widget sync pipeline (`GlobalPetStateBus`), standard vs. opt-in telemetry path, `KeystoreSecretBox` BYOK handling, OTA SHA-256 verifier, and app-UID sandboxed daemon lifecycle (`18088..18120`).
- **Build Locally (`arm64-v8a`, Android SDK 35):**
  ```bash
  git clone https://github.com/alwayspossible0-pixal/LivingPet.git
  cd LivingPet
  ./gradlew testDebugUnitTest assembleDebug
  ```
- **Contributing & Security:** Please read [`CONTRIBUTING.md`](CONTRIBUTING.md) and [`SECURITY.md`](SECURITY.md) before opening PRs.

---

## License

LivingPet is **dual-licensed**:
- **Open-Source:** Licensed under the **GNU General Public License v3.0 ([`GPL-3.0`](LICENSE))**.
- **Commercial:** Proprietary / closed-source commercial licensing is available separately from **Always Possible**.

---

<div align="center">
Powered by <b>ALWAYS POSSIBLE</b>
</div>
