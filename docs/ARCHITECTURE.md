# LivingPet Architecture

## 1. Widget Sync Pipeline
All 5 widget providers (`3x2`, `2x2`, `3x3`, `6x5`, `6x6 Auto`) subscribe to `GlobalPetStateBus`. Rendering is offloaded to `WidgetPetRenderer` and cached via `WidgetFrameCache` to minimize RemoteViews IPC overhead and battery drain.

## 2. Cactus Needle-3 Daemon Isolation
The offline inference binary (`livingpet_cactus`) is staged inside the app's private `no_backup/cactus/` directory and executed strictly under the app's own UID:
- **PID Tracking:** Exact child PID is written to `<filesDir>/cactus.pid`.
- **Verification:** Before sending `SIGTERM`/`SIGKILL`, `CactusProcessController` validates both `/proc/<pid>/status` (UID match, non-root) and `/proc/<pid>/cmdline` (exact package + binary match).
- **Port Allocation:** Dynamically binds an available loopback port in `18088..18120` to prevent `TIME_WAIT` collisions across restarts.

## 3. Telemetry & Modes
- **Non-Rooted:** Uses Android `BatteryManager` broadcasts and foreground `specialUse` listeners for instant charge/thermal state updates.
- **Rooted:** Optionally reads kernel `sysfs` nodes via `RootSysfsReader` for granular hardware metrics.
