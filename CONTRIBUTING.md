# Contributing

Thank you for helping make JA2800 BLE Controller safer and more useful.

## Ground rules

- Do not submit manufacturer APKs, XAPKs, DEX files, extracted resources, proprietary manuals, or decompiler output.
- Do not submit Bluetooth MAC addresses, device serial numbers, personal paths, API keys, signing keys, or unredacted logs.
- Describe only hardware and behavior you actually tested. Do not claim compatibility based only on a similar advertising name or UUID.
- Keep raw or exploratory BLE commands out of the normal user interface.
- Treat changes to power, temperature, battery protection, and protocol fields as device-safety changes.

## Development workflow

1. Use JDK 17 and Android SDK Platform 35.
2. Build and run JVM tests with `./gradlew testDebugUnitTest`.
3. Build the debug application with `./gradlew assembleDebug`.
4. For protocol changes, add or update tests in `app/src/test`.
5. Record actual device model, Android version, observed result, and any redacted logs in the pull request.

Unit tests do not prove refrigerator compatibility. Clearly distinguish JVM test results, Android build results, emulator checks, and physical-device validation.

## Reporting compatibility

Reports for another refrigerator should include its exact model and advertised BLE name. Remove MAC addresses and other unique identifiers. A successful connection alone is insufficient; report which controls and status fields were physically verified.
