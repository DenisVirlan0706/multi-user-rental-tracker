package repository.sqlite;

import domain.Item;
import domain.ItemStatus;
import infrastructure.PasswordHasher;
import infrastructure.Database;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.sql.SQLException;
import java.util.List;
import java.util.stream.Collectors;

import static org.junit.jupiter.api.Assertions.*;

/** sample-data.sql loads into a fresh schema, and every row maps through the repositories. */
class SampleDataTest extends RepositoryTestBase {

    private SqliteItemRepository items;
    private SqliteRentalRepository rentals;
    private long owner;

    @BeforeEach
    void loadSampleData() throws IOException, SQLException {
        String script = Files.readAllLines(Path.of("sample-data.sql")).stream()
                .filter(line -> !line.trim().startsWith("--"))
                .collect(Collectors.joining("\n"));
        for (String statement : script.trim().split(";\\s*")) exec(statement);

        items = new SqliteItemRepository(db);
        rentals = new SqliteRentalRepository(db);
        owner = new SqliteUserRepository(db).findFirst().orElseThrow().id();
    }

    @Test
    void ownerHasAtLeastSixListedItems() {
        assertTrue(items.findByOwner(owner).size() >= 6);
    }

    @Test
    void seedHasAvailableListingsAcrossMultipleOwners() throws SQLException {
        var counts = row("SELECT COUNT(*) AS items, COUNT(DISTINCT owner_id) AS owners "
                + "FROM listed_items WHERE status = 'available'");
        assertTrue(((Number) counts.get("items")).longValue() >= 6);
        assertTrue(((Number) counts.get("owners")).longValue() >= 2);
    }

    @Test
    void everyDemoAccountHasAWorkingBcryptCredential() throws SQLException {
        assertEquals(4, count("users"));
        assertDemoCredentials(db);
    }

    @Test
    void bundledDatabaseHasWorkingDemoAccountsAndMultipleOwners() throws Exception {
        Path copy = dir.resolve("bundled.db");
        Files.copy(Path.of("app.db"), copy);
        try (Database bundled = new Database(copy.toString())) {
            assertDemoCredentials(bundled);
            try (var st = bundled.connection().createStatement();
                 var rs = st.executeQuery("SELECT COUNT(*), COUNT(DISTINCT owner_id) FROM listed_items "
                         + "WHERE status = 'available'")) {
                assertTrue(rs.next());
                assertTrue(rs.getLong(1) >= 6);
                assertTrue(rs.getLong(2) >= 2);
            }
            try (var st = bundled.connection().createStatement();
                 var violations = st.executeQuery("PRAGMA foreign_key_check")) {
                assertFalse(violations.next());
            }
        }
    }

    private static void assertDemoCredentials(Database database) throws SQLException {
        PasswordHasher hasher = new PasswordHasher();
        SqliteUserRepository users = new SqliteUserRepository(database);
        try (var ps = database.connection().prepareStatement("SELECT password_hash FROM users WHERE username = ?")) {
            for (String username : List.of("liisa", "meelis", "kati", "toomas")) {
                ps.setString(1, username);
                try (var rs = ps.executeQuery()) {
                    assertTrue(rs.next());
                    String hash = rs.getString(1);
                    String password = username + "-demo-123";
                    assertTrue(hash.startsWith("$2b$"));
                    assertNotEquals(password, hash);
                    assertTrue(hasher.verify(password, hash));
                    assertFalse(hasher.verify("wrong-password", hash));
                    assertEquals(hash, users.findPasswordHash(username).orElseThrow());
                }
            }
        }
        assertTrue(users.findPasswordHash("unknown").isEmpty());
    }

    @Test
    void onlyItemsOutOnRentalHaveAnActiveRental() {
        for (Item item : items.findByOwner(owner)) {
            boolean active = rentals.findActiveByItem(item.id()).isPresent();
            if (item.status() == ItemStatus.RENTED) assertTrue(active, item.name() + " is rented");
            if (item.status() == ItemStatus.AVAILABLE) assertFalse(active, item.name() + " is available");
        }
    }

    @Test
    void activeRentalsLoadSoonestDueFirst() {
        List<String> due = rentals.findActiveByOwner(owner).stream().map(r -> Rows.format(r.end())).toList();

        assertFalse(due.isEmpty());
        assertEquals(due.stream().sorted().toList(), due);
    }
}
