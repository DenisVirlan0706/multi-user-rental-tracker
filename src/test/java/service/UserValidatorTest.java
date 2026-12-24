package service;


import exception.BusinessRuleException;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.NullAndEmptySource;
import org.junit.jupiter.params.provider.ValueSource;

import static org.junit.jupiter.api.Assertions.*;

    class UserValidatorTest {
        private static final String GOOD_NAME = "alice_01";
        private static final String GOOD_PASSWORD = "secret123";

        private final UserValidator validator = new UserValidator();

        private String messageOf(String username, String password) {
            return assertThrows(BusinessRuleException.class,
                    () -> validator.validate(username, password)).getMessage();
        }

        @Test
        void acceptsTypicalCredentials() {
            assertDoesNotThrow(() -> validator.validate(GOOD_NAME, GOOD_PASSWORD));
        }

        @Test
        void acceptsUsernameAtBothLengthLimits() {
            assertDoesNotThrow(() -> validator.validate("abc", GOOD_PASSWORD));
            assertDoesNotThrow(() -> validator.validate("a".repeat(20), GOOD_PASSWORD));
        }

        @Test
        void acceptsUsernameWithSurroundingSpaces() {
            assertDoesNotThrow(() -> validator.validate("  alice  ", GOOD_PASSWORD));
        }

        @ParameterizedTest
        @NullAndEmptySource
        @ValueSource(strings = {"   ", "\t"})
        void rejectsBlankUsername(String username) {
            assertEquals("Username cannot be empty.", messageOf(username, GOOD_PASSWORD));
        }

        @ParameterizedTest
        @ValueSource(strings = {"a", "ab"})
        void rejectsTooShortUsername(String username) {
            assertEquals("Username must be 3 to 20 characters.", messageOf(username, GOOD_PASSWORD));
        }

        @Test
        void rejectsTooLongUsername() {
            assertEquals("Username must be 3 to 20 characters.", messageOf("a".repeat(21), GOOD_PASSWORD));
        }

        @ParameterizedTest
        @ValueSource(strings = {"bad name", "bad-name", "bad.name", "bad@name", "ștefan"})
        void rejectsUsernameWithOtherCharacters(String username) {
            assertEquals("Username can only contain letters, digits and underscores.",
                    messageOf(username, GOOD_PASSWORD));
        }

        @ParameterizedTest
        @NullAndEmptySource
        @ValueSource(strings = {"        ", "\t"})
        void rejectsBlankPassword(String password) {
            assertEquals("Password cannot be empty.", messageOf(GOOD_NAME, password));
        }

        @Test
        void rejectsTooShortPassword() {
            assertEquals("Password must be at least 8 characters.", messageOf(GOOD_NAME, "1234567"));
        }

        @Test
        void acceptsPasswordAtBothLengthLimits() {
            assertDoesNotThrow(() -> validator.validate(GOOD_NAME, "12345678"));
            assertDoesNotThrow(() -> validator.validate(GOOD_NAME, "a".repeat(72)));
        }

        @Test
        void rejectsTooLongPassword() {
            assertEquals("Password must be at most 72 bytes.", messageOf(GOOD_NAME, "a".repeat(73)));
        }

        @Test
        void rejectsPasswordOver72BytesWithFewerCharacters() {
            assertEquals("Password must be at most 72 bytes.", messageOf(GOOD_NAME, "ș".repeat(37)));
        }

        @Test
        void checksUsernameBeforePassword() {
            assertEquals("Username cannot be empty.", messageOf("", ""));
        }
    }

