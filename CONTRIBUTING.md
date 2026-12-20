# Contributing to LivingPet

Contributions, bug reports, launcher compatibility fixes, and theme ideas are welcome!

LivingPet (`com.alwayspossible.livingpet`) is built **non-rooted-first** for everyday **`arm64-v8a` Android 12+ (`minSdk 31`)** users, with optional rooted telemetry isolated cleanly under **Settings -> Advanced**.

## Pull Request Guidelines
1. Fork the repository and create a focused branch (e.g., `fix/widget-launcher-fallback` or `feat/soft-glass-theme`).
2. Keep everyday Android compatibility first: avoid requiring root access, `su` calls, or special permissions for core pet/widget features.
3. Never hardcode or commit API keys (Gemini, Groq, etc.), `.env` secrets, or `.jks` signing keystores. All AI keys must remain user-supplied in-app via BYOK.
4. Keep `release.trigger` set to `none` in feature/bugfix PRs, and do not alter signing configs (`app/build.gradle.kts` / `always_possible_hardening.gradle`).
5. Run compilation & Robolectric tests locally before opening a PR:
   ```bash
   ./gradlew :app:compileDebugKotlin :app:testDebugUnitTest
   ```
6. Clearly describe what changed, why it helps everyday users, and note any device/launcher tested.

## Licensing Note
LivingPet is **dual-licensed**:
- Open-source contributions submitted to this repository are licensed under **GNU General Public License v3.0 (`GPL-3.0`)**. See [`LICENSE`](LICENSE).
- Separate commercial licensing is managed by **Always Possible**.
