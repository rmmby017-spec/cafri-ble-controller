package io.github.rmmby017spec.ja2800ble;

import java.nio.charset.StandardCharsets;
import java.util.Locale;

final class Hex {
    private Hex() {
    }

    static byte[] decode(String input) {
        String cleaned = input == null ? "" : input.trim();
        cleaned = cleaned.replaceAll("(?i)0x", "");
        cleaned = cleaned.replaceAll("[^0-9a-fA-F]", "");
        if (cleaned.length() == 0) {
            return new byte[0];
        }
        if ((cleaned.length() & 1) == 1) {
            throw new IllegalArgumentException("HEX は偶数桁で入力してください");
        }

        byte[] bytes = new byte[cleaned.length() / 2];
        for (int i = 0; i < bytes.length; i++) {
            int offset = i * 2;
            bytes[i] = (byte) Integer.parseInt(cleaned.substring(offset, offset + 2), 16);
        }
        return bytes;
    }

    static String encode(byte[] value) {
        if (value == null || value.length == 0) {
            return "";
        }

        StringBuilder out = new StringBuilder(value.length * 3);
        for (int i = 0; i < value.length; i++) {
            if (i > 0) {
                out.append(' ');
            }
            out.append(String.format(Locale.US, "%02X", value[i] & 0xFF));
        }
        return out.toString();
    }

    static String asciiPreview(byte[] value) {
        if (value == null || value.length == 0) {
            return "";
        }

        String text = new String(value, StandardCharsets.UTF_8);
        StringBuilder out = new StringBuilder(text.length());
        for (int i = 0; i < text.length(); i++) {
            char c = text.charAt(i);
            out.append(c >= 32 && c <= 126 ? c : '.');
        }
        return out.toString();
    }
}
