package infrastructure;

import domain.Item;
import domain.User;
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
import service.AuthService;
import service.ItemService;
import service.ItemValidator;
import service.OwnershipChecker;
import service.RentalService;
import service.Session;
import service.UserService;
import transport.ConsoleApp;

import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.PrintStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Path;
import java.time.Clock;
import java.time.Instant;
import java.util.List;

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
            Wiring w = new Wiring(db);
            User ownerUser = w.users.insert("owner");
            User renterUser = w.users.insert("renter");
            long owner = ownerUser.id();
            long renter = renterUser.id();

            w.session.login(ownerUser);
            var item = w.itemService.listItem("Drill", "Cordless", 4);
            w.session.login(renterUser);
            var rental = w.rentalService.recordRental(item.id(), 2);
            w.session.login(ownerUser);
            w.rentalService.confirmReturn(rental.id());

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
            Wiring w = new Wiring(db);
            User user = w.users.insert(password, hash);
            long id = user.id();
            w.session.login(user);
            assertThrows(UniqueViolationException.class, () -> w.users.insert(password, hash));
            assertThrows(BusinessRuleException.class, () -> w.itemService.listItem("Drill", hash, -1));
            try (var ps = db.connection().prepareStatement("UPDATE users SET created_at = ? WHERE id = ?")) {
                ps.setString(1, password);
                ps.setLong(2, id);
                ps.executeUpdate();
            }
            assertThrows(MappingException.class, () -> w.users.findById(id));
            db.close();
            assertThrows(DatabaseConnectionException.class, () -> w.users.findPasswordHash(password));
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
            Wiring w = new Wiring(db);
            w.session.login(w.users.insert("owner"));
            try (var st = db.connection().createStatement()) {
                st.executeUpdate("DROP TABLE listed_items");
            } catch (java.sql.SQLException error) {
                fail(error);
            }
            var output = new ByteArrayOutputStream();
            new ConsoleApp(new ByteArrayInputStream("2\n5\n".getBytes(StandardCharsets.UTF_8)),
                    new PrintStream(output), w.userService, w.authService, w.itemService,
                    w.rentalService, w.session).run();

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
            Wiring w = new Wiring(db);
            w.session.login(w.users.insert("owner"));
            var failingService = new ItemService(w.items, w.rentals, w.session, new ItemValidator(), w.ownership) {
                @Override
                public List<Item> inventory() {
                    throw new IllegalStateException("internal-details-must-stay-private");
                }
            };
            var output = new ByteArrayOutputStream();
            new ConsoleApp(new ByteArrayInputStream("2\n5\n".getBytes(StandardCharsets.UTF_8)),
                    new PrintStream(output), w.userService, w.authService, failingService,
                    w.rentalService, w.session).run();

            String screen = output.toString(StandardCharsets.UTF_8);
            assertTrue(screen.contains("Something went wrong."));
            assertTrue(screen.contains("Goodbye!"));
            assertEvent("ERROR", "app.unexpected", "error=IllegalStateException");
            assertFalse(screen.contains("internal-details-must-stay-private"));
            assertFalse(text().contains("internal-details-must-stay-private"));
        }
    }
    @Test
    void authenticationEventsLogIdsAndFixedReasonsNeverCredentials() {
        String password = "never-log-this-password-2";
        try (Database db = open()) {
            Wiring w = new Wiring(db);
            User user = w.authService.register("alice", password);
            w.authService.login("alice", password);
            assertThrows(BusinessRuleException.class,
                    () -> w.authService.login("alice", "wrong-password-1"));

            assertEvent("INFO", "auth.registered", "user_id=" + user.id());
            assertEvent("INFO", "auth.login", "user_id=" + user.id());
            assertEvent("WARN", "auth.rejected", "reason=invalid_credentials");
        }
        assertFalse(text().contains(password));
        assertFalse(text().contains("wrong-password-1"));
        assertFalse(text().contains("alice"));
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

    /** Wires repositories, session and services the same way Main does. */
    private static final class Wiring {
        final SqliteUserRepository users;
        final SqliteItemRepository items;
        final SqliteRentalRepository rentals;
        final Session session = new Session();
        final OwnershipChecker ownership = new OwnershipChecker(session);
        final UserService userService;
        final AuthService authService;
        final ItemService itemService;
        final RentalService rentalService;

        Wiring(Database db) {
            users = new SqliteUserRepository(db);
            items = new SqliteItemRepository(db);
            rentals = new SqliteRentalRepository(db);
            userService = new UserService(users);
            authService = new AuthService(users, new PasswordHasher(), session);
            itemService = new ItemService(items, rentals, session, new ItemValidator(), ownership);
            rentalService = new RentalService(items, rentals, users, Clock.systemUTC(), session, ownership);
        }
    }
}
