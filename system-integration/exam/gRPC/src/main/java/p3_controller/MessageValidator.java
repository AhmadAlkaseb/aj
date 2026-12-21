package p3_controller;

import p5_security.xss.XssProtection;

public final class MessageValidator {
    private MessageValidator() {
    }

    public static String validateRoomName(String value) {
        String normalized = requireText(value, "room name", 100);
        // Kontrollér originalen: trim() kan ellers skjule kontroltegn i starten og slutningen.
        rejectControlCharacters(value, false);
        XssProtection.requirePlainText(normalized);
        return normalized;
    }

    public static String validateSender(String value) {
        String normalized = requireText(value, "sender", 80);
        rejectControlCharacters(value, false);
        XssProtection.requirePlainText(normalized);
        return normalized;
    }

    public static String validateContent(String value) {
        String normalized = requireText(value, "message content", 2000);
        rejectControlCharacters(value, true);
        XssProtection.requirePlainText(normalized);
        return normalized;
    }

    private static String requireText(String value, String fieldName, int maxLength) {
        if (value == null) {
            throw new IllegalArgumentException(fieldName + " is required");
        }
        String normalized = value.trim();
        if (normalized.isEmpty()) {
            throw new IllegalArgumentException(fieldName + " must not be blank");
        }
        if (normalized.length() > maxLength) {
            throw new IllegalArgumentException(
                    fieldName + " must be at most " + maxLength + " characters");
        }
        return normalized;
    }

    private static void rejectControlCharacters(String value, boolean allowNewlines) {
        for (int i = 0; i < value.length(); i++) {
            char character = value.charAt(i);
            boolean allowedWhitespace = allowNewlines
                    && (character == '\n' || character == '\r' || character == '\t');
            if (Character.isISOControl(character) && !allowedWhitespace) {
                throw new IllegalArgumentException("Text contains a disallowed control character");
            }
        }
    }
}
