package infrastructure;

import exception.BusinessRuleException;
import exception.DatabaseConnectionException;
import exception.MappingException;
import exception.UniqueViolationException;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import repository.sqlite.SqliteItemRepository;
import repository.sqlite.SqliteRentalRepository;
import repository.sqlite.SqliteUserRepository;
import service.ItemService;
import service.RentalService;
import service.UserService;
import transport.ConsoleApp;

import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.PrintStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Path;
import java.time.Clock;
import java.time.Instant;

import static org.junit.jupiter.api.Assertions.*;

class LoggingIntegrationTest {
    @TempDir
    Path dir;
    private final ByteArrayOutputStream logs = new ByteArrayOutputStream();
    private PrintStream originalErr;

    @BeforeEach
    void captureLogs() {
        originalErr = System.err;
        System.setErr(new PrintStream(logs, true, StandardCharsets.UTF_8));
    }

    @AfterEach
    void restoreLogs() {
        System.setErr(originalErr);
    }

    @Test
    void successfulRentalFlowLogsIdsAndConnectionLifecycle() {
        try (Database db = open()) {
            var users = new SqliteUserRepository(db);
            var items = new SqliteItemRepository(db);
            var rentals = new SqliteRentalRepository(db);
            var itemService = new ItemService(items, rentals);
            var rentalService = new RentalService(items, rentals, users, Clock.systemUTC());
            long owner = users.insert("owner").id();
            long renter = users.insert("renter").id();
            var item = itemService.listItem(owner, "Drill", "Cordless", 4);
            var rental = rentalService.recordRental(item.id(), "renter", 2);
            rentalService.confirmReturn(rental.id());

            assertEvent("INFO", "item.listed", "item_id=" + item.id(), "owner_id=" + owner);
            assertEvent("INFO", "rental.created", "rental_id=" + rental.id(), "item_id=" + item.id(), "renter_id=" + renter);
            assertEvent("INFO", "return.confirmed", "rental_id=" + rental.id());
        }
        assertEvent("INFO", "db.opened");
        assertEvent("INFO", "db.closed");
        text().lines().filter(line -> line.contains(" | "))
                .forEach(line -> assertDoesNotThrow(() -> Instant.parse(line.split(" \\| ")[0])));
    }

    @Test
    void validationConstraintMappingAndClosedConnectionHaveExpectedLevelsWithoutCredentials() throws Exception {
        String password = "never-log-this-password";
        String hash = new PasswordHasher().hash(password);
        try (Database db = open()) {
            var users = new SqliteUserRepository(db);
            var items = new SqliteItemRepository(db);
            var rentals = new SqliteRentalRepository(db);
            var service = new ItemService(items, rentals);
            long id = users.insert(password, hash).id();
            assertThrows(UniqueViolationException.class, () -> users.insert(password, hash));
            assertThrows(BusinessRuleException.class, () -> service.listItem(id, "Drill", hash, -1));
            try (var ps = db.connection().prepareStatement("UPDATE users SET created_at = ? WHERE id = ?")) {
                ps.setString(1, password);
                ps.setLong(2, id);
                ps.executeUpdate();
            }
            assertThrows(MappingException.class, () -> users.findById(id));
            db.close();
            assertThrows(DatabaseConnectionException.class, () -> users.findPasswordHash(password));
        }

        assertEvent("WARN", "db.query", "op=user.insert", "error=UniqueViolationException");
        assertEvent("WARN", "validation.failed", "entity=Item", "field=cost_per_day", "reason=negative");
        assertEvent("ERROR", "db.mapping", "op=user.find", "error=MappingException");
        assertEvent("ERROR", "db.query", "op=user.credential", "error=DatabaseConnectionException");
        assertFalse(text().contains(password));
        assertFalse(text().contains(hash));
        assertFalse(text().contains("SQLITE_"));
    }

    @Test
    void startupFailureIsLoggedWithoutRawPathOrDriverMessage() {
        assertThrows(DatabaseConnectionException.class, () -> new Database(dir.resolve("missing/app.db").toString()));

        assertEvent("ERROR", "db.connection", "op=open");
        assertFalse(text().contains(dir.toString()));
    }

    @Test
    void consoleReportsDatabaseFailureWithoutExposingSqlAndCanReturnToMenu() {
        try (Database db = open()) {
            var users = new SqliteUserRepository(db);
            var items = new SqliteItemRepository(db);
            var rentals = new SqliteRentalRepository(db);
            users.insert("owner");
            try (var st = db.connection().createStatement()) {
                st.executeUpdate("DROP TABLE listed_items");
            } catch (java.sql.SQLException error) {
                fail(error);
            }
            var output = new ByteArrayOutputStream();
            new ConsoleApp(new ByteArrayInputStream("2\n5\n".getBytes(StandardCharsets.UTF_8)),
                    new PrintStream(output), new UserService(users), new ItemService(items, rentals),
                    new RentalService(items, rentals, users, Clock.systemUTC())).run();

            String screen = output.toString(StandardCharsets.UTF_8);
            assertTrue(screen.contains("Could not complete the operation."));
            assertTrue(screen.contains("Goodbye!"));
            assertFalse(screen.contains("SQLITE_"));
            assertFalse(screen.contains("no such table"));
            assertEvent("WARN", "operation.rejected", "error=RepositoryException");
        }
    }

    @Test
    void unexpectedMenuFailureIsLoggedAndTheNextChoiceStillWorks() {
        try (Database db = open()) {
            var users = new SqliteUserRepository(db);
            var items = new SqliteItemRepository(db);
            var rentals = new SqliteRentalRepository(db);
            users.insert("owner");
            var failingService = new ItemService(items, rentals) {
                @Override
                public java.util.List<domain.Item> inventory(long ownerId) {
                    throw new IllegalStateException("internal-details-must-stay-private");
                }
            };
            var output = new ByteArrayOutputStream();
            new ConsoleApp(new ByteArrayInputStream("2\n5\n".getBytes(StandardCharsets.UTF_8)),
                    new PrintStream(output), new UserService(users), failingService,
                    new RentalService(items, rentals, users, Clock.systemUTC())).run();

            String screen = output.toString(StandardCharsets.UTF_8);
            assertTrue(screen.contains("Something went wrong."));
            assertTrue(screen.contains("Goodbye!"));
            assertEvent("ERROR", "app.unexpected", "error=IllegalStateException");
            assertFalse(screen.contains("internal-details-must-stay-private"));
            assertFalse(text().contains("internal-details-must-stay-private"));
        }
    }

    private Database open() {
        return new Database(dir.resolve("test.db").toString());
    }

    private String text() {
        return logs.toString(StandardCharsets.UTF_8);
    }

    private void assertEvent(String level, String event, String... fields) {
        String line = text().lines().filter(entry -> entry.contains(" | " + event + " |")
                && entry.matches(".* \\| " + level + "\\s+\\| .*"))
                .findFirst().orElseThrow();
        assertTrue(line.matches(".* \\| " + level + "\\s+\\| .*"), line);
        for (String field : fields) assertTrue(line.contains(field), line);
    }
}
