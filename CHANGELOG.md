# Changelog

All notable changes to LivingPet will be documented in this file.

## [Unreleased]
### Added
- Automated GitHub Actions CI/CD pipeline with signed ARM64 APK builds and SHA-256 checksums.
- Strict app-UID PID lifecycle management (`CactusProcessController`) for the offline Cactus daemon.
- Dynamic loopback port allocation (`18088..18120`) to eliminate bind collisions.

### Fixed
- Eliminated `pkill` / root shell calls from daemon watchdogs to prevent interference with external processes.
