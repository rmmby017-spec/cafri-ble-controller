package io.github.rmmby017spec.ja2800ble;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;
import static org.junit.Assert.fail;

import org.junit.Test;

public final class Ja2800ProtocolTest {
    @Test
    public void checksumMatchesKnownPowerCommand() {
        byte[] frame = Hex.decode("AA C0 F1 01 00 00 00 00 00 00 00 00 00 00 5D");
        assertEquals(0x5D, Ja2800Protocol.checksum(frame, 14) & 0xFF);
    }

    @Test
    public void temperatureEncodingMatchesKnownFrame() {
        assertEquals(
                "AA C0 F1 01 00 00 05 00 00 00 00 00 00 01 63",
                Ja2800Protocol.setTemperature(5));
    }

    @Test
    public void negativeTemperatureUsesSignedByte() {
        assertEquals(0xFB, Ja2800Protocol.encodeTemperature(-5) & 0xFF);
        assertEquals(-5, Ja2800Protocol.decodeTemperature((byte) 0xFB));
        assertEquals(
                "AA C0 F1 01 00 00 FB 00 00 00 00 00 00 01 59",
                Ja2800Protocol.setTemperature(-5));
    }

    @Test
    public void parsesStatusResponse() {
        byte[] frame = statusFrame(1, 1, 5, 1, 0, 2);
        Ja2800Protocol.Status status = Ja2800Protocol.parseStatus(frame);

        assertNotNull(status);
        assertTrue(status.powerOn);
        assertEquals(1, status.currentTempC);
        assertEquals(5, status.setTempC);
        assertEquals(1, status.energyState);
        assertEquals(0, status.tempUnit);
        assertEquals(2, status.batteryState);
    }

    @Test
    public void parsesNegativeTemperatures() {
        Ja2800Protocol.Status status = Ja2800Protocol.parseStatus(statusFrame(0, -7, -20, 0, 0, 1));

        assertNotNull(status);
        assertFalse(status.powerOn);
        assertEquals(-7, status.currentTempC);
        assertEquals(-20, status.setTempC);
    }

    @Test
    public void rejectsInvalidFrames() {
        assertNull(Ja2800Protocol.parseStatus(null));
        assertNull(Ja2800Protocol.parseStatus(new byte[] {(byte) 0xAA, (byte) 0xC0}));

        byte[] wrongCommand = statusFrame(1, 1, 5, 1, 0, 2);
        wrongCommand[2] = (byte) 0xF1;
        assertNull(Ja2800Protocol.parseStatus(wrongCommand));

        byte[] wrongChecksum = statusFrame(1, 1, 5, 1, 0, 2);
        wrongChecksum[14] ^= 0x01;
        assertNull(Ja2800Protocol.parseStatus(wrongChecksum));
    }

    @Test
    public void rejectsOutOfRangeTemperatures() {
        assertTemperatureRejected(-26);
        assertTemperatureRejected(21);
    }

    private static void assertTemperatureRejected(int value) {
        try {
            Ja2800Protocol.setTemperature(value);
            fail("Expected temperature rejection: " + value);
        } catch (IllegalArgumentException expected) {
            // Expected.
        }
    }

    private static byte[] statusFrame(
            int power,
            int currentTemp,
            int setTemp,
            int energy,
            int unit,
            int battery) {
        byte[] frame = new byte[] {
                (byte) 0xAA, (byte) 0xC0, (byte) 0xF2, (byte) power,
                (byte) currentTemp, 0x00, (byte) setTemp, (byte) energy,
                (byte) unit, (byte) battery, 0x00, 0x00, 0x00, 0x00, 0x00
        };
        frame[14] = Ja2800Protocol.checksum(frame, 14);
        return frame;
    }
}
