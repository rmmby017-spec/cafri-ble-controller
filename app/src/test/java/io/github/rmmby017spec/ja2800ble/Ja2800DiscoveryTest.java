package io.github.rmmby017spec.ja2800ble;

import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

import java.util.Arrays;
import java.util.Collections;

import org.junit.Test;

public final class Ja2800DiscoveryTest {
    @Test
    public void acceptsWaymanNamesWithoutDependingOnSuffix() {
        assertTrue(Ja2800Discovery.matchesCandidateName("WaymanBleQX"));
        assertTrue(Ja2800Discovery.matchesCandidateName("WaymanBleQK"));
        assertTrue(Ja2800Discovery.matchesCandidateName("WAYMAN-custom"));
    }

    @Test
    public void acceptsOtherExistingCandidateMarkers() {
        assertTrue(Ja2800Discovery.matchesCandidateName("CAFRI"));
        assertTrue(Ja2800Discovery.matchesCandidateName("JA2800 fridge"));
    }

    @Test
    public void rejectsUnrelatedOrMissingNames() {
        assertFalse(Ja2800Discovery.matchesCandidateName(null));
        assertFalse(Ja2800Discovery.matchesCandidateName("Bluetooth speaker"));
    }

    @Test
    public void recognizesKnownAdvertisedService() {
        assertTrue(Ja2800Discovery.advertisesKnownService(Arrays.asList(
                "00001800-0000-1000-8000-00805f9b34fb",
                "0000FFF0-0000-1000-8000-00805F9B34FB")));
        assertFalse(Ja2800Discovery.advertisesKnownService(Collections.singletonList(
                "00001800-0000-1000-8000-00805f9b34fb")));
        assertFalse(Ja2800Discovery.advertisesKnownService(null));
    }

    @Test
    public void autoConnectRequiresExactlyOneCandidate() {
        assertFalse(Ja2800Discovery.shouldAutoConnect(0, false));
        assertTrue(Ja2800Discovery.shouldAutoConnect(1, false));
        assertFalse(Ja2800Discovery.shouldAutoConnect(2, false));
        assertFalse(Ja2800Discovery.shouldAutoConnect(1, true));
    }
}
