# JA2800 BLE Controller device test record

This record documents validation of the renamed JA2800 BLE Controller application before the `v0.1.1` release. Do not publish refrigerator MAC addresses, Android device serial numbers, screenshots containing device addresses, or unredacted Bluetooth logs.

## Test record

- Date: 2026-08-13
- Test method: Maintainer-assisted ADB and UIAutomator automation
- Application name: JA2800 BLE Controller
- Application ID: `io.github.rmmby017spec.ja2800ble`
- App versionName: `0.1.0`
- App versionCode: `34`
- App build: Debug APK installed as a separate application alongside the legacy application ID
- Android device: Samsung Galaxy S26 Ultra (`SM-S948Z`)
- Android version: Android 16 (API 36)
- Refrigerator: JAPAN AVE. JA2800
- Total checks: 36
- Software-verifiable checks: 34 PASS
- Failures: 0
- Not verified: 2 physical checks
- Initial refrigerator state: power ON, configured temperature 10 C, ECO mode, voltage protection M
- Final refrigerator state: power ON, configured temperature 10 C, ECO mode, voltage protection M

The renamed application and application ID were tested successfully. After this test, only release version metadata and documentation were updated for `v0.1.1`; BLE protocol and control behavior were not changed.

## v0.1.2 automatic-connection regression test

- Date: 2026-08-13
- Application ID: `io.github.rmmby017spec.ja2800ble`
- App versionName: `0.1.2`
- App versionCode: `36`
- Android device: Samsung Galaxy S26 Ultra (`SM-S948Z`)
- Refrigerator: JAPAN AVE. JA2800
- Initial and final state: power OFF, configured temperature 10 C, ECO mode, voltage protection M

The following checks were confirmed from application logs and valid JA2800 `F2` status responses:

- [x] One scan action found the verified `WaymanBleQX` advertisement and its advertised `FFF0` service UUID.
- [x] The app waited approximately two seconds after the first matching candidate was found.
- [x] With one matching candidate, scanning stopped and the app connected automatically without a fixed MAC address.
- [x] GATT connection, service discovery, notification/indication subscriptions, and status retrieval completed successfully.
- [x] Power ON and OFF were each confirmed by a subsequent status response.
- [x] Configured temperature changed from 10 C to 11 C and was restored to 10 C.
- [x] MAX and ECO were each confirmed, and ECO was restored.
- [x] Voltage protection L, H, and M were each confirmed, and M was restored.
- [x] A normal disconnect completed with GATT status 0.
- [x] A second scan rediscovered the refrigerator and automatically reconnected after the same discovery window.
- [x] State retrieval after reconnection reported power OFF, configured temperature 10 C, ECO mode, and voltage protection M.

The multiple-candidate fallback remains covered by deterministic unit tests and code review. It was not physically tested because only one matching refrigerator was present.

## Verified software checks

- [x] ADB reported exactly one authorized `SM-S948Z` device.
- [x] JA2800 BLE Controller `0.1.0` (`versionCode 34`) with application ID `io.github.rmmby017spec.ja2800ble` was installed.
- [x] The legacy `jp.cafri.controller` application remained installed and its data was not cleared.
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
- [x] The initial power ON, configured temperature 10 C, ECO mode, and voltage-protection M state was restored and reported.
- [x] The app exited without continued reconnect activity; logcat contained no JA2800 BLE Controller crash, ANR, Java exception, SecurityException, or non-zero GATT error.

## Not verified by ADB

- [ ] Physical compressor operation and operating sound were not verified by ADB.
- [ ] Current-temperature accuracy was not compared with an independent calibrated thermometer.

These physical observations are **NOT VERIFIED**, not PASS. The received current-temperature field was validated only as a correctly parsed BLE status value.

## Compatibility boundary

This result applies only to the tested Samsung Galaxy S26 Ultra (`SM-S948Z`) and JAPAN AVE. JA2800 combination. Other Android devices and refrigerator models remain unverified and are not guaranteed to work.

## Release gate

Do not publish a future release if a control changes the wrong setting, the selected device differs from the intended refrigerator, status values are parsed incorrectly, or the app crashes. Record failures before changing code so regressions remain reproducible.
