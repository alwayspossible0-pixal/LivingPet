# Changelog

All notable changes to **LivingPet** (`com.alwayspossible.livingpet`) will be documented in this file.

> Dual-licensed under **GPL-3.0** (open-source) and a separate **Always Possible** commercial license.

## [Unreleased]
### Added
- **Everyday Non-Rooted-First Experience:** Standard Android `BatteryManager` & sticky power telemetry are now the default (`Settings -> Advanced` houses optional root `sysfs` and engine diagnostics, collapsed by default).
- **3-Step First-Run Onboarding & Launcher Fallback:** Added *Welcome -> Pick Starter Pet -> 1-Tap Pin Widget* flow with clear manual widget instructions when launchers decline auto-pinning.
- **Manual In-App BYOK Key Controls:** Dedicated Settings section for optional Gemini & Groq keys with local `KeystoreSecretBox` encryption, Show/Hide toggles, **Test**, and **Clear** actions (zero hardcoded keys).
- **In-App GitHub Releases Updater (`arm64`):** Built-in OTA updater with `Stable Only` default + optional Pre-releases channel, release notes viewer, live progress, `SHA256SUMS.txt` verification, and `FileProvider` one-tap install.
- **Material 3 Soft-Glass Redesign:** Balanced midnight-slate dark/adaptive palette, refined **Home / Themes / Settings** navigation, and 550+ themes including 3D holograms, JSON theme bundles, and photo-to-widget FX.
- **Quiet Hours & Local Habit Engine:** Scheduled Quiet Hours dimming, tap-to-react haptic feedback, and 100% local Room charging/interaction habit tracking.
- **Network Resilience & Self-Healing Widgets:** HTTP Range resume with metered cellular guards, screen-off polling pause, OEM launcher throttling, unlock widget rebinding, and redacted crash/issue reporting.

### Fixed
- Eliminated `pkill` and root daemon shell calls in favor of app-UID `/proc` PID verification (`CactusProcessController`) and dynamic loopback ports (`18088..18120`).
- Fixed widget top-left alignment offsets across `6x6 Auto-Resize` / `6x5 Showcase` and resolved stale charging state after unplugging power.
- Hardened `FloatingCharacterService`, `BootReceiver`, `WidgetSyncHelper`, WebView surface teardown, and OTA unknown-sources permission return for Android 14–16.
