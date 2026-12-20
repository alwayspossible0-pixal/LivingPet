## LivingPet Alpha Pre-Release

### Highlights
- **Non-Rooted-First Everyday UX (`arm64-v8a`):** Default device telemetry now runs cleanly on standard Android APIs (`BatteryManager` + `specialUse` foreground monitor) without requiring root, while optional root/sysfs and local engine diagnostics remain tucked under **Settings -> Advanced**.
- **Material 3 Soft-Glass UI & 3-Step Onboarding:** Refreshed palette and streamlined **Home / Settings / Insights** layout with guided first-run onboarding (*Welcome -> Pick Starter Pet -> 1-Tap Pin Widget*) and a manual launcher widget fallback guide.
- **Manual In-App BYOK Key Controls:** Dedicated local **Gemini** and **Groq** key management in Settings with `KeystoreSecretBox` encryption, Show/Hide toggles, **Test**, and **Clear** actions (zero hardcoded keys).
- **In-App GitHub Releases OTA Updater:** Check for `arm64` APK updates right from Settings (`Stable Only` default or optional pre-releases), inspect release notes, verify `SHA256SUMS.txt` checksums, and install in one tap via `FileProvider`.
- **5 Synchronized Widgets & 550+ Themes:** Full `3x2 Habitat`, `2x2`/`3x3`/`6x5` Transparent, and `6x6 Auto-Resize` widgets with Iron Man armors, 3D holograms, and Photo-to-Widget FX.

### Fixes & Improvements
- **Build & Compiler Fix:** Fixed Kotlin visibility mismatch in `AiNeonPetGenerator.kt` (`testGeminiApiKey` / `testGroqApiKey` marked `internal`) so `:app:compileDebugKotlin` and `testDebugUnitTest` pass cleanly.
- **Safe Sandboxed Cactus Lifecycle:** Replaced `pkill` and root daemon shell calls with strict app-UID PID-file and `/proc` verification plus dynamic loopback port allocation (`18088..18120`).
- **Instant Plug/Unplug Sync & Centered Widgets:** Resolved stale `EAT / CHARGING` state on unplug and aligned full-bleed widget framing.
