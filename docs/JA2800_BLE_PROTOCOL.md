# JA2800 BLE protocol notes

This document records only behavior represented by the JA2800 BLE Controller source. It is not a manufacturer specification. Unknown bytes are intentionally labeled `Unknown`.

## Transport

- Transport: Bluetooth Low Energy GATT
- Verified advertised device name: `WaymanBleQX`
- Candidate name markers: `Wayman`, `CAFRI`, `JA2800`
- Service UUID: **Unknown**. The implementation discovers every service dynamically.
- Command characteristic: a 128-bit UUID in Bluetooth base-UUID form, represented by the implementation as short UUID `0xFFF1`
- Status request/response characteristic: short UUID `0xFFF4`; requests fall back to `0xFFF1` if `0xFFF4` is not writable
- Client Characteristic Configuration Descriptor: `00002902-0000-1000-8000-00805f9b34fb`

## Frame convention

Confirmed command frames are 15 bytes:

```text
AA C0 COMMAND ... CHECKSUM
```

- Bytes 0-1: fixed header `AA C0`
- Byte 2: command (`F0` status request, `F1` setting command)
- Bytes 3-13: command fields; undocumented positions are `Unknown`
- Byte 14: checksum

The implemented checksum is `(sum(bytes 0 through 13) + 1) mod 256`.

## Commands

| Operation | Frame |
| --- | --- |
| Get status | `AA C0 F0 00 00 00 00 00 00 00 00 00 00 00 5B` |
| Power off | `AA C0 F1 00 00 00 00 00 00 00 00 00 00 00 5C` |
| Power on | `AA C0 F1 01 00 00 00 00 00 00 00 00 00 00 5D` |
| MAX | `AA C0 F1 01 00 00 00 00 00 00 00 00 00 02 5F` |
| ECO | `AA C0 F1 01 00 00 00 01 00 00 00 00 00 02 60` |
| Voltage L | `AA C0 F1 01 00 00 00 00 00 00 00 00 00 04 61` |
| Voltage M | `AA C0 F1 01 00 00 00 00 00 01 00 00 00 04 62` |
| Voltage H | `AA C0 F1 01 00 00 00 00 00 02 00 00 00 04 63` |

### Temperature setting

```text
AA C0 F1 01 00 00 TT 00 00 00 00 00 00 01 CC
```

- `TT`: signed 8-bit Celsius value, two's-complement for negative values
- Confirmed accepted application range: -25 through +20 C
- `CC`: checksum
- All remaining positions: `Unknown`

## Status response

The parser accepts a checksum-valid frame of at least 15 bytes beginning with `AA C0 F2`.

| Byte | Meaning |
| --- | --- |
| 0 | `AA` header |
| 1 | `C0` header |
| 2 | `F2` status response |
| 3 | Power: `00` off, `01` on |
| 4 | Current temperature, signed 8-bit Celsius |
| 5 | Unknown |
| 6 | Configured temperature, signed 8-bit Celsius |
| 7 | Energy mode: `00` MAX, `01` ECO |
| 8 | Temperature-unit field; semantic mapping is Unknown |
| 9 | Voltage protection: `00` L, `01` M, `02` H |
| 10-13 | Unknown |
| 14 | Checksum |

Frames with an invalid header, command, power value, length, or checksum are rejected by `Ja2800Protocol.parseStatus`.

## Evidence boundary

The repository contains no manufacturer source, APK, XAPK, DEX, decompiled resource, or reverse-engineering workspace. These notes describe the clean project implementation and the behavior documented by its maintainer. Compatibility with other products is not established.
