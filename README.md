# JA2800 BLE Controller

JA2800 BLE Controller is an unofficial Android BLE client for controlling a JAPAN AVE. JA2800 portable refrigerator.

The project was created because the official CAFRI Android application was not usable on the maintainer's newer Android device. This is an independent implementation and contains no source code, APK, XAPK, DEX, extracted resource, or other file from the official application.

**This project is not affiliated with, endorsed by, or supported by JAPAN AVE., CAFRI, or the manufacturer.** Product and company names are used only to identify the hardware this client is intended to operate.

## Release status

`v0.1.2` adds automatic connection when exactly one JA2800 candidate is found. The app waits two seconds after the first candidate appears, connects automatically if the candidate remains unique, and retains manual selection when multiple candidates are present. This flow was validated on the documented Galaxy S26 Ultra and JA2800 combination on 2026-08-13. See the [device test record](docs/DEVICE_TEST_CHECKLIST.md) for the exact scope and limitations.

## Supported hardware and verified environment

| Item | Status |
| --- | --- |
| Refrigerator | JAPAN AVE. JA2800 |
| BLE advertising name | `WaymanBleQX` on the verified unit |
| Android device | Samsung Galaxy S26 Ultra (`SM-S948Z`), Android 16 (API 36) |
| Android API | Minimum 23, target 35 |
| Current release metadata | `versionName 0.1.2`, `versionCode 36` |
| Verified automatic-connection build | `versionName 0.1.2`, `versionCode 36`, application ID `io.github.rmmby017spec.ja2800ble` |
| BLE automatic connection | Verified with one `WaymanBleQX` candidate on the documented JA2800 and Galaxy S26 Ultra |
| Other refrigerator models | Not verified; compatibility is not guaranteed |

Only one refrigerator unit and one Android device are documented as verified. No claim is made about user count, broad compatibility, or other Wayman-based appliances.

## Implemented features

- Scan for nearby BLE devices and automatically connect when exactly one JA2800 candidate remains after a two-second discovery window
- Keep manual device selection when multiple candidates are found or automatic connection is unavailable
- Highlight names containing `Wayman`, `CAFRI`, or `JA2800`
- Match Wayman-family names without depending on suffixes such as `QX` or `QK`
- Power on and off
- Display current and configured temperature
- Set temperature from -25 C to +20 C
- Select MAX or ECO mode
- Select L, M, or H voltage protection
- Subscribe to GATT notifications/indications and poll status

The app does not use Wi-Fi, cloud services, analytics, accounts, or API keys.

On the documented hardware combination, testing confirmed BLE scanning, JA2800 discovery, GATT connection, current and configured temperature retrieval, configured-temperature changes including a negative value, power ON/OFF, ECO/MAX, voltage protection L/M/H, disconnect, and reconnection. Physical compressor operation and current-temperature accuracy against an independent thermometer were not verified by ADB.

## Requirements

- Android Studio with Android SDK Platform 35
- JDK 17, which is the supported JDK baseline for Android Gradle Plugin 8.7
- A phone or tablet with Bluetooth LE
- A JA2800 available nearby for device-level validation

The repository includes the Gradle Wrapper. Android Studio can use its bundled JDK 17.

## Build

Open the repository root in Android Studio, allow Gradle sync to finish, then run the `app` configuration.

From a terminal with `JAVA_HOME` pointing to JDK 17 and Android SDK configuration available:

```powershell
.\gradlew.bat clean testDebugUnitTest lintDebug assembleDebug
```

The debug APK is written to `app/build/outputs/apk/debug/app-debug.apk`.

## Install

For local testing, use Android Studio's Run button with USB debugging enabled, or install the locally built debug APK with Android Debug Bridge:

```powershell
adb install -r app\build\outputs\apk\debug\app-debug.apk
```

Do not publish or distribute a debug APK as a trusted release. Public releases should be built from a tagged commit and signed through a documented maintainer process.

## Bluetooth permissions

- Android 12 and newer: Nearby devices / Bluetooth scan and connect
- Android 11 and older: Location permission is required by the Android BLE scanning API

The manifest declares `neverForLocation` for Bluetooth scanning on newer Android versions. The app does not request Internet permission.

## Usage

1. Power the JA2800 refrigerator.
2. Open JA2800 BLE Controller and grant the requested Bluetooth permission.
3. Tap **機器をスキャン**.
4. If exactly one candidate whose advertised name contains Wayman, CAFRI, or JA2800 is found, the app waits two seconds for additional candidates and then connects automatically.
5. If multiple candidates are found, select the intended refrigerator from the list. Candidates are marked with a star.
6. Wait for **接続完了。操作できます**.
7. Use the power, temperature, ECO/MAX, and voltage-protection controls.

Confirm the advertised name and physical device before connecting. BLE addresses and nearby device names may be visible on screen and in Android debug logs.

## Known limitations

- Only JA2800 behavior has been verified.
- Service discovery is dynamic, but command and response characteristics are identified by the short UUIDs `0xFFF1` and `0xFFF4`.
- There is no automatic reconnect loop after a completed disconnection.
- There is no cryptographic device authentication in the observed protocol.
- Automatic connection uses advertising identity and does not use a fixed Bluetooth MAC address. If multiple matching candidates are present, the user must choose manually.
- The UI applies an optimistic value after a command is queued; the next valid status response is authoritative.
- The protocol documentation is based only on behavior represented by this implementation. Unknown bytes remain undocumented.

## Troubleshooting

- No devices appear: verify Bluetooth and permissions, power-cycle the refrigerator, then scan again nearby.
- The device appears but does not connect: stop other apps connected to the refrigerator and retry.
- Connected but controls are unavailable: wait for GATT service discovery. Disconnect and reconnect if `0xFFF1`/`0xFFF4` are not discovered.
- Status does not update: reconnect and keep the phone within BLE range.
- Android Studio cannot build: verify JDK 17, SDK Platform 35, and network access for the first Gradle dependency download.

## Protocol and development

- [Protocol notes](docs/JA2800_BLE_PROTOCOL.md)
- [Physical-device test checklist](docs/DEVICE_TEST_CHECKLIST.md)
- [Contributing](CONTRIBUTING.md)
- [Security policy](SECURITY.md)
- [Changelog](CHANGELOG.md)
- [Third-party notices](THIRD_PARTY_NOTICES.md)

## License

The independently written project source is available under the [MIT License](LICENSE). The standard Gradle Wrapper retains its own Apache License 2.0 notices; see [THIRD_PARTY_NOTICES.md](THIRD_PARTY_NOTICES.md).

## Reference links

- Manufacturer support page: https://japan-ave.com/app-2
- JA2800 manual: http://japan-ave.com/wp-content/uploads/2021/02/JA2800-manual.pdf

These external materials are references only and are not included in this repository.
