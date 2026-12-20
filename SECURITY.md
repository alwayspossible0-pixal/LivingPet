# Security Policy

## Core Security Posture (Non-Rooted First)
- **Zero-Root Default:** LivingPet (`com.alwayspossible.livingpet`, `arm64-v8a`) runs on standard Android permissions by default. Optional `RootSysfsReader` hardware hooks are disabled out of the box and strictly opt-in under **Settings -> Advanced**.
- **No Hardcoded API Keys (BYOK Only):** LivingPet ships with zero embedded AI API keys. Optional **Gemini** and **Groq** keys entered manually by the user are encrypted locally on-device with `KeystoreSecretBox`, masked in the UI, redacted from logs via `SecuritySanitizer`, and transmitted only over strict HTTPS to their respective official endpoints.
- **Process Sandbox Isolation:** If enabled under **Settings -> Advanced**, the optional offline Cactus daemon runs strictly inside LivingPet's Android app UID with `/proc/<pid>` ownership verification and an explicit PID file (`cactus.pid`). LivingPet never uses `pkill` or root daemon shells.
- **Verified `arm64` OTA Updates:** In-app updates fetch `*-arm64.apk` releases from `alwayspossible0-pixal/LivingPet` over HTTPS and validate `SHA256SUMS.txt` SHA-256 digests prior to launching Android's `FileProvider` package installer.

## Licensing
LivingPet is dual-licensed under **GPL-3.0** for open-source distribution and a separate commercial license from **Always Possible**.

## Reporting a Vulnerability
If you discover a security issue, credential leak risk, or signature/updater vulnerability, please open a **private GitHub Security Advisory** instead of a public issue so it can be patched before disclosure.
