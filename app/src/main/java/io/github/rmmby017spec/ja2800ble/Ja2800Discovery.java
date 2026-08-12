package io.github.rmmby017spec.ja2800ble;

import java.util.List;
import java.util.Locale;

final class Ja2800Discovery {
    static final String KNOWN_SERVICE_UUID = "0000fff0-0000-1000-8000-00805f9b34fb";

    private Ja2800Discovery() {
    }

    static boolean matchesCandidateName(String name) {
        if (name == null) {
            return false;
        }
        String lower = name.toLowerCase(Locale.US);
        return lower.contains("wayman") || lower.contains("cafri") || lower.contains("ja2800");
    }

    static boolean advertisesKnownService(List<String> serviceUuids) {
        if (serviceUuids == null) {
            return false;
        }
        for (String uuid : serviceUuids) {
            if (KNOWN_SERVICE_UUID.equalsIgnoreCase(uuid)) {
                return true;
            }
        }
        return false;
    }

    static boolean shouldAutoConnect(int candidateCount, boolean autoConnectSuppressed) {
        return candidateCount == 1 && !autoConnectSuppressed;
    }
}
