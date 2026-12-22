## LivingPet Stable Release

### Highlights
- **Non-Rooted-First Everyday UX (`arm64-v8a`):** Default device telemetry runs on standard Android APIs (`BatteryManager` + `specialUse` foreground monitor) with upfront runtime permission onboarding, while optional root/`sysfs` and engine diagnostics remain opt-in under **Settings -> Advanced**.
- **Material 3 Soft-Glass UI & 3-Step Onboarding:** Streamlined **Home / Themes / Settings** layout with guided first-run onboarding (*Welcome -> Pick Starter Pet -> 1-Tap Pin Widget*) and a manual launcher fallback guide.
- **Quiet Hours, Tap-to-React & Local Habit Memory:** Haptic tap reactions, user-scheduled dim Quiet Hours, and 100% local Room habit/streak memory that tunes pet mood and aura without notification spam.
- **Self-Healing 5-Widget Ecosystem & Shareable Themes:** AMOLED-coalesced updates across `3x2 Habitat`, `2x2`/`3x3`/`6x5` Transparent, and `6x6 Auto-Resize` widgets with OEM refresh throttling, screen-off pause, unlock rebinding, and JSON theme bundle import/export.
- **Manual In-App BYOK & Offline Cactus Daemon:** Local encrypted **Gemini** / **Groq** key management (Show/Hide, Test, Clear) with graceful offline fallback, plus sandboxed resumable Cactus model/daemon management with SHA-256 verification and app-UID PID isolation.
- **Resilient OTA & One-Tap Diagnostics:** HTTP Range-resumable APK downloads with metered-network guard, `SHA256SUMS.txt` verification, partial-file cleanup, `ACTION_MANAGE_UNKNOWN_APP_SOURCES` return auto-install, and redacted logcat / pre-filled GitHub issue reporting.

### Fixes & Hardening
- Hardened `FloatingCharacterService`, `BootReceiver`, `PetDashboardViewModel`, `WidgetSyncHelper`, and WebView/window teardown for Android 14–16 background, Direct Boot, and overlay restrictions.
- Added fallback debug keystore handling when external Termux keystores are absent while preserving signed `alwaysPossible` release builds in CI.
