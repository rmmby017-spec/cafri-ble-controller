# Changelog

All notable changes to this project will be documented in this file.

## [0.1.1] - 2026-08-13

- Renamed the project to JA2800 BLE Controller.
- Changed the Android application ID to `io.github.rmmby017spec.ja2800ble`.
- Revalidated JA2800 BLE functionality on a Samsung Galaxy S26 Ultra (`SM-S948Z`).
- Recorded 34 software-verifiable device checks as passed, with no failures.
- Advanced Android release metadata to `versionName 0.1.1` and `versionCode 35`.
- Made no BLE protocol or control behavior changes.

## [0.1.0] - 2026-08-13

Initial open-source release.

- Scan nearby BLE devices and let the user select a refrigerator.
- Highlight advertised names containing Wayman, CAFRI, or JA2800.
- Connect to a JA2800 over BLE GATT and discover services dynamically.
- Control power, configured temperature, ECO/MAX mode, and L/M/H voltage protection.
- Parse and display current temperature and configured state from valid status frames.
- Serialize GATT operations and subscribe to notifications or indications.
- Reject malformed status frames and out-of-range temperature commands.
- Include JVM protocol tests, Android Lint, a debug build workflow, protocol notes, and contributor/security documentation.
- Validate BLE scanning, JA2800 discovery, GATT connection, state retrieval, controls, disconnect, and reconnection on a Samsung Galaxy S26 Ultra (`SM-S948Z`) and JAPAN AVE. JA2800.

Physical compressor operation and current-temperature accuracy against an independent thermometer were not verified by ADB. Other Android devices and refrigerator models remain unverified.
