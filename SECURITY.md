# Security policy

## Supported version

Only the latest source on the default branch will be considered for security fixes after public development begins. No public release line exists yet.

## Reporting a vulnerability

Until a private security-reporting address is configured, do not publish exploitable details in a public issue. Contact the repository owner privately through the account that publishes this repository. The maintainer should add a dedicated security contact before publication.

Include the affected version, Android version, reproduction steps, impact, and a minimal redacted log. Never include a device MAC address, signing key, API key, or personal information.

## Security model

- The application has no Internet permission and does not use a cloud service.
- Device control is local over BLE.
- The app does not expose a BroadcastReceiver or documented Intent API for BLE commands.
- Arbitrary raw HEX input is not available in the normal UI.
- The observed device protocol has no cryptographic authentication represented in this implementation. Users should operate only their own device and remain within physical monitoring range.

## Out of scope

Security properties of the refrigerator firmware, manufacturer application, Android Bluetooth stack, and unverified refrigerator models are outside this repository's control.
