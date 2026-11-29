package repository.sqlite;

import exception.DatabaseConnectionException;
import exception.UniqueViolationException;
import infrastructure.Database;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.nio.file.Path;
import java.util.List;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.*;

class JdbcTest {

    @TempDir
    Path dir;
    private Database db;
    private Jdbc jdbc;

    @BeforeEach
    void open() {
        db = new Database(dir.resolve("test.db").toString());
        jdbc = new Jdbc(db.connection());
    }

    @AfterEach
    void close() {
        db.close();
    }

    @Test
    void insertReturnsTheGeneratedIdAndListReadsItBack() {
        long first = insertUser("liisa");
        long second = insertUser("meelis");

        List<String> names = jdbc.list("list", "SELECT username FROM users ORDER BY id", ps -> {}, rs -> rs.getString(1));

        assertEquals(first + 1, second);
        assertEquals(List.of("liisa", "meelis"), names);
    }

    @Test
    void firstIsEmptyWhenNoRowMatches() {
        Optional<String> none = jdbc.first("first", "SELECT username FROM users WHERE id = ?",
                ps -> ps.setLong(1, 42), rs -> rs.getString(1));

        assertTrue(none.isEmpty());
    }

    @Test
    void updateReturnsTheNumberOfChangedRows() {
        insertUser("liisa");

        assertEquals(1, jdbc.update("rename", "UPDATE users SET username = 'liis' WHERE username = ?",
                ps -> ps.setString(1, "liisa")));
        assertEquals(0, jdbc.update("rename", "UPDATE users SET username = 'x' WHERE username = ?",
                ps -> ps.setString(1, "nobody")));
    }

    @Test
    void sqlFailuresAreTranslated() {
        insertUser("liisa");

        assertThrows(UniqueViolationException.class, () -> insertUser("liisa"));
    }

    @Test
    void everyOperationOnAClosedConnectionThrowsDatabaseConnectionException() {
        db.close();

        assertThrows(DatabaseConnectionException.class, () -> insertUser("liisa"));
        assertThrows(DatabaseConnectionException.class,
                () -> jdbc.list("list", "SELECT 1", ps -> {}, rs -> rs.getInt(1)));
        assertThrows(DatabaseConnectionException.class,
                () -> jdbc.update("update", "UPDATE users SET password_hash = NULL", ps -> {}));
    }

    private long insertUser(String username) {
        return jdbc.insert("insert", "INSERT INTO users (username) VALUES (?)", ps -> ps.setString(1, username));
    }
}
