# Galaxy S26 Ultra / JA2800 device test record

This record documents the physical-device validation performed before the initial `v0.1.0` release. Do not publish refrigerator MAC addresses, Android device serial numbers, or unredacted Bluetooth logs.

## Test record

- Date: 2026-08-13
- Test method: Maintainer-assisted ADB and UIAutomator automation
- App versionName: `0.1.0`
- App versionCode: `34`
- App build: Debug APK installed as an update without clearing app data
- Android device: Samsung Galaxy S26 Ultra (`SM-S948Z`)
- Android version: Android 16 (API 36)
- Refrigerator: JAPAN AVE. JA2800
- Software checks: 32 PASS
- Failures: 0
- Final refrigerator state: power OFF, configured temperature 10 C, ECO mode, voltage protection M

The test was performed before the initial Git commit. No BLE, UI, or protocol source was changed after the tested APK was built; only release documentation and metadata were updated for publication.

## Verified software checks

- [x] ADB reported exactly one authorized `SM-S948Z` device.
- [x] CAFRI BLE Controller `0.1.0` (`versionCode 34`) was installed.
- [x] The application started without crashing or producing an ANR.
- [x] Required Bluetooth scan and connect permissions were granted.
- [x] BLE scanning started from the application.
- [x] The JA2800 candidate appeared as `WaymanBleQX` and was highlighted with a star.
- [x] The displayed JA2800 candidate could be selected.
- [x] BLE GATT connected with status 0.
- [x] Required GATT services and characteristics were discovered.
- [x] Notification and indication subscriptions completed with status 0.
- [x] Initial power, current temperature, configured temperature, ECO/MAX, and voltage-protection state were received from valid JA2800 status frames.
- [x] Power ON was sent.
- [x] A subsequent JA2800 status frame reported power ON.
- [x] Current temperature was received as a valid signed integer value.
- [x] Configured temperature was changed from 10 C to 11 C.
- [x] A subsequent JA2800 status frame reported 11 C.
- [x] Configured temperature was restored to 10 C.
- [x] A negative configured temperature of -1 C was sent.
- [x] A subsequent JA2800 status frame reported -1 C with the signed byte value `0xFF`.
- [x] Configured temperature was restored to 10 C after the negative-temperature test.
- [x] ECO mode was set and reported by a subsequent status frame.
- [x] MAX mode was set and reported by a subsequent status frame.
- [x] The initial ECO mode was restored and reported.
- [x] Voltage protection L was set and reported.
- [x] Voltage protection M was set and reported.
- [x] Voltage protection H was set and reported.
- [x] The initial voltage protection M setting was restored and reported.
- [x] A normal application-initiated disconnect completed with GATT status 0.
- [x] A fresh scan rediscovered the same `WaymanBleQX` candidate.
- [x] Reconnection, service discovery, subscriptions, and state retrieval succeeded.
- [x] Power OFF was sent and a subsequent JA2800 status frame reported power OFF.
- [x] The app exited without continued reconnect activity; logcat contained no CAFRI crash, ANR, Java exception, SecurityException, or non-zero GATT error.

## Not verified by ADB

- [ ] Physical compressor operation and operating sound were not verified by ADB.
- [ ] Current-temperature accuracy was not compared with an independent calibrated thermometer.

These physical observations are **NOT VERIFIED**, not PASS. The received current-temperature field was validated only as a correctly parsed BLE status value.

## Compatibility boundary

This result applies only to the tested Samsung Galaxy S26 Ultra (`SM-S948Z`) and JAPAN AVE. JA2800 combination. Other Android devices and refrigerator models remain unverified and are not guaranteed to work.

## Release gate

Do not publish a future release if a control changes the wrong setting, the selected device differs from the intended refrigerator, status values are parsed incorrectly, or the app crashes. Record failures before changing code so regressions remain reproducible.
