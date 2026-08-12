package io.github.rmmby017spec.ja2800ble;

import java.util.Locale;

/** Pure Java encoder/decoder for the JA2800 frames confirmed by this project. */
final class Ja2800Protocol {
    static final int MIN_TEMP_C = -25;
    static final int MAX_TEMP_C = 20;

    static final String GET_STATUS = "AA C0 F0 00 00 00 00 00 00 00 00 00 00 00 5B";
    static final String POWER_OFF = "AA C0 F1 00 00 00 00 00 00 00 00 00 00 00 5C";
    static final String POWER_ON = "AA C0 F1 01 00 00 00 00 00 00 00 00 00 00 5D";
    static final String ENERGY_MAX = "AA C0 F1 01 00 00 00 00 00 00 00 00 00 02 5F";
    static final String ENERGY_ECO = "AA C0 F1 01 00 00 00 01 00 00 00 00 00 02 60";
    static final String BATTERY_L = "AA C0 F1 01 00 00 00 00 00 00 00 00 00 04 61";
    static final String BATTERY_M = "AA C0 F1 01 00 00 00 00 00 01 00 00 00 04 62";
    static final String BATTERY_H = "AA C0 F1 01 00 00 00 00 00 02 00 00 00 04 63";

    private Ja2800Protocol() {
    }

    static String setTemperature(int tempC) {
        requireTemperature(tempC);
        byte[] frame = new byte[] {
                (byte) 0xAA, (byte) 0xC0, (byte) 0xF1, 0x01, 0x00,
                0x00, encodeTemperature(tempC), 0x00, 0x00, 0x00,
                0x00, 0x00, 0x00, 0x01, 0x00
        };
        frame[frame.length - 1] = checksum(frame, frame.length - 1);
        return Hex.encode(frame);
    }

    static byte encodeTemperature(int tempC) {
        requireTemperature(tempC);
        return (byte) tempC;
    }

    static int decodeTemperature(byte value) {
        return value;
    }

    static byte checksum(byte[] bytes, int length) {
        if (bytes == null || length < 0 || length > bytes.length) {
            throw new IllegalArgumentException("Invalid checksum range");
        }
        int sum = 0;
        for (int i = 0; i < length; i++) {
            sum += bytes[i] & 0xFF;
        }
        return (byte) ((sum + 1) & 0xFF);
    }

    static Status parseStatus(byte[] frame) {
        if (frame == null || frame.length < 15) {
            return null;
        }
        if ((frame[0] & 0xFF) != 0xAA
                || (frame[1] & 0xFF) != 0xC0
                || (frame[2] & 0xFF) != 0xF2) {
            return null;
        }
        if (checksum(frame, 14) != frame[14]) {
            return null;
        }
        int power = frame[3] & 0xFF;
        if (power != 0 && power != 1) {
            return null;
        }
        return new Status(
                power == 1,
                decodeTemperature(frame[4]),
                decodeTemperature(frame[6]),
                frame[7] & 0xFF,
                frame[8] & 0xFF,
                frame[9] & 0xFF);
    }

    private static void requireTemperature(int tempC) {
        if (tempC < MIN_TEMP_C || tempC > MAX_TEMP_C) {
            throw new IllegalArgumentException(String.format(
                    Locale.US,
                    "Temperature must be between %d and %d C",
                    MIN_TEMP_C,
                    MAX_TEMP_C));
        }
    }

    static final class Status {
        final boolean powerOn;
        final int currentTempC;
        final int setTempC;
        final int energyState;
        final int tempUnit;
        final int batteryState;

        Status(boolean powerOn, int currentTempC, int setTempC, int energyState, int tempUnit, int batteryState) {
            this.powerOn = powerOn;
            this.currentTempC = currentTempC;
            this.setTempC = setTempC;
            this.energyState = energyState;
            this.tempUnit = tempUnit;
            this.batteryState = batteryState;
        }
    }
}
