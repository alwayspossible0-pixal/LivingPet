## LivingPet Alpha Pre-Release

### Highlights
- **In-App GitHub Releases OTA Updater:** Added a built-in OTA checker connected to `alwayspossible0-pixal/LivingPet` with `Stable Only` and `Include Pre-releases (Alpha/Beta/RC)` channel toggles, semantic version comparison, release notes dialog, live download progress (% + MB), `SHA256SUMS.txt` verification, and one-tap `FileProvider` APK installation.
- **40+ Full-Body Iron Man Armor Suits & 5-Layer Neon Engine:** Expanded the Visit Theme Store catalog with head-to-toe Iron Man armors featuring tri-color multi-tube neon vector artwork for `6x6 Auto-Resize`, `6x5 Showcase`, and `3x3` widgets.
- **3D Stark Lab Holograms & Photo-to-Suit Importer:** Added movie-grade 3D Hologram themes and an interactive importer converting realistic suit photos into transparent neon or J.A.R.V.I.S. hologram live widgets.

### Fixes & Improvements
- **Safe Cactus Daemon Lifecycle:** Removed all `pkill` and `su` daemon commands in favor of strict app-UID PID-file and `/proc` lifecycle verification (`18088..18120` dynamic port, `--max 384`, auto-restart watchdog) so external Termux/Gradle processes are never touched.
- **AiNeonGen Model Priority:** Updated Gemini REST fallback chain to prioritize `gemini-3.5-flash-lite` before `gemini-3.8-flash` and `gemini-flash-latest`.
- **Live Plug/Unplug Battery Sync & Widget Centering:** Fixed stale `EAT / CHARGING` state on charger unplug with `specialUse` foreground monitoring and live sticky battery reads, plus centered full-bleed widget rendering.
