package infrastructure;

import exception.DatabaseConnectionException;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.nio.file.Files;
import java.nio.file.Path;
import java.sql.ResultSet;
import java.sql.DriverManager;
import java.sql.SQLException;
import java.sql.Statement;
import java.util.ArrayList;
import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

class DatabaseTest {

    @TempDir
    Path dir;

    @Test
    void createsTheFileAndAllTablesWhenMissing() throws SQLException {
        Path file = dir.resolve("app.db");

        try (Database db = new Database(file.toString())) {
            assertTrue(Files.exists(file));
            assertEquals(List.of("listed_items", "rentals", "users"), tables(db));
        }
    }

    @Test
    void enablesForeignKeys() throws SQLException {
        try (Database db = new Database(dir.resolve("app.db").toString());
             Statement st = db.connection().createStatement();
             ResultSet rs = st.executeQuery("PRAGMA foreign_keys")) {
            assertEquals(1, rs.getInt(1));
        }
    }

    @Test
    void reopeningAnExistingFileKeepsItsData() throws SQLException {
        String file = dir.resolve("app.db").toString();
        try (Database db = new Database(file); Statement st = db.connection().createStatement()) {
            st.executeUpdate("INSERT INTO users (username) VALUES ('liisa')");
        }

        try (Database db = new Database(file);
             Statement st = db.connection().createStatement();
             ResultSet rs = st.executeQuery("SELECT username FROM users")) {
            assertTrue(rs.next());
            assertEquals("liisa", rs.getString(1));
            assertFalse(rs.next());
        }
    }

    @Test
    void closeClosesTheConnection() throws SQLException {
        Database db = new Database(dir.resolve("app.db").toString());

        db.close();

        assertTrue(db.connection().isClosed());
    }

    @Test
    void pathInMissingDirectoryThrowsDatabaseConnectionException() {
        String file = dir.resolve("no-such-dir").resolve("app.db").toString();

        assertThrows(DatabaseConnectionException.class, () -> new Database(file));
    }

    @Test
    void fileThatIsNotADatabaseThrowsDatabaseConnectionException() throws Exception {
        Path file = dir.resolve("notes.db");
        Files.writeString(file, "this is plain text, not an SQLite database file");

        assertThrows(DatabaseConnectionException.class, () -> new Database(file.toString()));
    }

    private static List<String> tables(Database db) throws SQLException {
        List<String> names = new ArrayList<>();
        try (Statement st = db.connection().createStatement();
             ResultSet rs = st.executeQuery(
                     "SELECT name FROM sqlite_master WHERE type = 'table' AND name NOT LIKE 'sqlite_%' ORDER BY name")) {
            while (rs.next()) names.add(rs.getString(1));
        }
        return names;
    }

    @Test
    void migratesLegacyUsersWithoutDroppingDataAndCanReopen() throws SQLException {
        String file = dir.resolve("legacy.db").toString();
        try (var connection = DriverManager.getConnection("jdbc:sqlite:" + file);
             Statement st = connection.createStatement()) {
            st.executeUpdate("CREATE TABLE users (id INTEGER PRIMARY KEY AUTOINCREMENT, "
                    + "username TEXT NOT NULL UNIQUE, password TEXT, created_at TEXT NOT NULL)");
            st.executeUpdate("INSERT INTO users VALUES (7, 'legacy', NULL, '2026-06-01 09:00:00')");
        }

        try (Database db = new Database(file); Statement st = db.connection().createStatement()) {
            st.executeUpdate("INSERT INTO listed_items (owner_id, item_name, description, cost_per_day) "
                    + "VALUES (7, 'Drill', 'Legacy item', 4)");
            try (ResultSet row = st.executeQuery("SELECT * FROM users WHERE id = 7")) {
                assertTrue(row.next());
                assertEquals("legacy", row.getString("username"));
                assertEquals("2026-06-01 09:00:00", row.getString("created_at"));
                assertNull(row.getString("password_hash"));
            }
            st.executeUpdate("UPDATE users SET password_hash = 'stored-hash' WHERE id = 7");
        }

        try (Database db = new Database(file);
             Statement st = db.connection().createStatement();
             ResultSet row = st.executeQuery("SELECT password_hash FROM users WHERE id = 7")) {
            assertTrue(row.next());
            assertEquals("stored-hash", row.getString(1));
            try (Statement items = db.connection().createStatement();
                 ResultSet item = items.executeQuery("SELECT owner_id, item_name FROM listed_items")) {
                assertTrue(item.next());
                assertEquals(7, item.getLong(1));
                assertEquals("Drill", item.getString(2));
            }
        }
    }
}
