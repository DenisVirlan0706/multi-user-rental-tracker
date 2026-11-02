package infrastructure;

import exception.DatabaseConnectionException;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.nio.file.Files;
import java.nio.file.Path;
import java.sql.ResultSet;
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
}
