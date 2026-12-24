package infrastructure;

import org.junit.jupiter.api.Test;

import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.*;
import org.junit.jupiter.api.io.TempDir;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;
class AppLoggerTest {
    private final List<String> lines = new ArrayList<>();
    private final AppLogger logger = new AppLogger(
            Clock.fixed(Instant.parse("2026-11-22T10:00:00Z"), ZoneOffset.UTC), lines::add);

    @Test
    void writesTimestampLevelEventAndSortedContextOnOneLine() {
        logger.info("rental.created", Map.of("rental_id", 42, "item_id", 7));
        logger.warn("validation.failed", Map.of("reason", "negative"));
        logger.error("db.query", Map.of("error", "constraint_violation"));

        assertEquals("2026-11-22T10:00:00Z | INFO  | rental.created | item_id=7 rental_id=42", lines.get(0));
        assertEquals("2026-11-22T10:00:00Z | WARN  | validation.failed | reason=negative", lines.get(1));
        assertEquals("2026-11-22T10:00:00Z | ERROR | db.query | error=constraint_violation", lines.get(2));
    }

    @Test
    void redactsSensitiveFieldsAndBcryptEvenUnderAnUnrelatedKey() {
        String hash = new PasswordHasher().hash("logger-password-123");
        logger.info("auth.test", Map.of("password", "logger-password-123", "Password_Hash", hash,
                "credential", "private", "reason", "invalid " + hash, "user_id", 1));

        String line = lines.get(0);
        assertFalse(line.contains("logger-password-123"));
        assertFalse(line.contains(hash));
        assertFalse(line.contains("private"));
        assertTrue(line.contains("password=[REDACTED]"));
        assertTrue(line.contains("Password_Hash=[REDACTED]"));
        assertTrue(line.contains("user_id=1"));
    }

    @Test
    void escapesSeparatorsAndNewlinesSoContextCannotForgeAnEntry() {
        Map<String, Object> fields = new LinkedHashMap<>();
        fields.put("bad\nkey", "line1\r\n | ERROR | forged=yes");
        fields.put("optional", null);

        logger.warn("event\n| forged", fields);

        String line = lines.get(0);
        assertEquals(1, line.lines().count());
        assertEquals(3, line.chars().filter(c -> c == '|').count());
        assertTrue(line.contains("bad_key=line1_____ERROR___forged_yes"));
        assertTrue(line.contains("optional=null"));
    }
    @Test
    void writesLineToLogFile(@TempDir Path dir) throws IOException {
        Path file = dir.resolve("app.log");

        AppLogger.outputFor(file.toString()).accept("first line");

        assertEquals(List.of("first line"), Files.readAllLines(file));
    }

    @Test
    void appendsInsteadOfOverwriting(@TempDir Path dir) throws IOException {
        Path file = dir.resolve("app.log");

        AppLogger.outputFor(file.toString()).accept("first line");
        AppLogger.outputFor(file.toString()).accept("second line");

        assertEquals(List.of("first line", "second line"), Files.readAllLines(file));
    }

    @Test
    void worksWithoutLogPath() {
        assertDoesNotThrow(() -> AppLogger.outputFor(null).accept("line"));
        assertDoesNotThrow(() -> AppLogger.outputFor("  ").accept("line"));
    }

    @Test
    void doesNotThrowWhenFileCannotBeWritten(@TempDir Path dir) {
        assertDoesNotThrow(() -> AppLogger.outputFor(dir.toString()).accept("line"));
    }
    @Test
    void failsOnPurpose() {
        org.junit.jupiter.api.Assertions.fail("Demo: the pipeline must block this PR");
    }
}
