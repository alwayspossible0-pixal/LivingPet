# LivingPet Architecture

LivingPet (`com.alwayspossible.livingpet`) targets **`arm64-v8a` Android 12+ devices (`minSdk = 31`, `targetSdk = 35`)** with a **non-rooted-first** runtime design and optional power-user diagnostics gated behind **Settings -> Advanced**.

## 1. UI, Onboarding & State Architecture
- **Material 3 Soft-Glass UI:** Balanced midnight-slate + adaptive dynamic accent palette rendered cleanly across 3 primary tabs (**Home**, **Settings**, **Insights**).
- **3-Step First-Run Onboarding:** Guides everyday users through *Welcome -> Pick Starter Pet -> 1-Tap Pin Widget* with an inline manual launcher fallback dialog for launchers that restrict `requestPinAppWidget`.
- **Single-Source State Sync (`GlobalPetStateBus`):** All 5 synchronized widget providers (`3x2 Habitat`, `2x2 Transparent`, `3x3 Transparent`, `6x5 Showcase`, `6x6 Auto-Resize`) and the optional floating overlay read from one coordinated state stream. Rendering is offloaded to `WidgetPetRenderer` and backed by `WidgetFrameCache` to stay well inside RemoteViews Binder budgets.

## 2. Telemetry Path (Non-Rooted Default + Optional Root)
- **Standard Android Default (`rootModeEnabled = false`):** Uses sticky `ACTION_BATTERY_CHANGED` intents, `BatteryManager` hardware plug flags, and a `specialUse` foreground monitor service for instant plug/unplug and thermal reactions—requiring zero root access.
- **Optional Root Enhancement (`Settings -> Advanced`):** Power users on rooted devices can explicitly opt in to `RootSysfsReader` kernel `sysfs` wattage/thermal reads with automatic `BatteryManager` fallback.

## 3. Manual BYOK & Security Boundary
- **Zero Hardcoded Keys:** No AI API keys are bundled in source, Gradle configs, or resources.
- **Local Keystore Encryption (`KeystoreSecretBox`):** Optional user-provided **Gemini** or **Groq** keys are entered manually in-app, encrypted locally on-device, validated via direct HTTPS `/models` checks (`Show/Hide`, `Test`, `Clear`), and scrubbed from diagnostics by `SecuritySanitizer`.

## 4. In-App GitHub Releases OTA Updater (`arm64`)
- `UpdateManager` queries GitHub Releases (`alwayspossible0-pixal/LivingPet`), defaulting to `Stable Only` with an optional pre-release toggle (`alpha`/`beta`/`rc`).
- Downloads `*-arm64.apk` into app-scoped `Downloads/ota_downloads/`, verifies `SHA256SUMS.txt` digests before prompting, and installs via `FileProvider` (`REQUEST_INSTALL_PACKAGES`).

## 5. Optional Sandboxed Local Engine (`CactusProcessController`)
- When enabled under **Settings -> Advanced**, the optional Cactus Needle-3 binary (`livingpet_cactus`) is staged inside private `no_backup/cactus/` storage and executed strictly under LivingPet's own Android app UID (never `pkill` or root daemon shells).
- Exact child PIDs are tracked in `<filesDir>/cactus.pid`, verified against `/proc/<pid>/status` (UID match) and `/proc/<pid>/cmdline`, and bound dynamically across loopback ports `18088..18120`.
