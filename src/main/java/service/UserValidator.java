
package service;

import exception.BusinessRuleException;
import infrastructure.AppLogger;

import java.util.Map;
import java.util.regex.Pattern;

public class UserValidator {
    private static final int MIN_USERNAME_LENGTH = 3;
    private static final int MAX_USERNAME_LENGTH = 20;
    private static final int MIN_PASSWORD_LENGTH = 8;
    private static final int MAX_PASSWORD_LENGTH = 72; // bcrypt only uses the first 72 bytes
    private static final Pattern USERNAME_CHARS = Pattern.compile("[A-Za-z0-9_]+");

    public void validate(String username, String password) {
        validateUsername(username);
        validatePassword(password);
    }

    private void validateUsername(String username) {
        if (username == null || username.isBlank()) {
            fail("username", "blank", "Username cannot be empty.");
        }
        String clean = username.trim();
        if (clean.length() < MIN_USERNAME_LENGTH || clean.length() > MAX_USERNAME_LENGTH) {
            fail("username", "bad_length", "Username must be 3 to 20 characters.");
        }
        if (!USERNAME_CHARS.matcher(clean).matches()) {
            fail("username", "bad_characters", "Username can only contain letters, digits and underscores.");
        }
    }

    private void validatePassword(String password) {
        if (password == null || password.isBlank()) {
            fail("password", "blank", "Password cannot be empty.");
        }
        if (password.length() < MIN_PASSWORD_LENGTH) {
            fail("password", "too_short", "Password must be at least 8 characters.");
        }
        if (password.length() > MAX_PASSWORD_LENGTH) {
            fail("password", "too_long", "Password must be at most 72 characters.");
        }
    }

    /** Logs only which rule failed, never the username or password itself. */
    private static void fail(String field, String reason, String message) {
        AppLogger.get().warn("validation.failed", Map.of("entity", "User", "field", field, "reason", reason));
        throw new BusinessRuleException(message);
    }
}


