package repository.sqlite;

import domain.User;
import exception.MappingException;
import exception.NotFoundException;
import exception.NotNullViolationException;
import exception.UniqueViolationException;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.sql.SQLException;
import java.time.LocalDateTime;
import java.util.Map;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.*;

class SqliteUserRepositoryTest extends RepositoryTestBase {

    private SqliteUserRepository users;

    @BeforeEach
    void createRepository() {
        users = new SqliteUserRepository(db);
    }

    // ---------- insert ----------

    @Test
    void insertStoresTheUsernameAndTheDatabaseSetsCreatedAt() throws SQLException {
        User user = users.insert("liisa");

        Map<String, Object> row = row("SELECT * FROM users WHERE id = ?", user.id());
        assertEquals("liisa", row.get("username"));
        assertNull(row.get("password"));
        assertNotNull(LocalDateTime.parse((String) row.get("created_at"), Rows.TIMESTAMP));
        assertEquals(1, count("users"));
    }

    // ---------- find ----------

    @Test
    void findByIdReturnsTheStoredRow() throws SQLException {
        long id = users.insert("liisa").id();

        User found = users.findById(id);

        Map<String, Object> row = row("SELECT * FROM users WHERE id = ?", id);
        assertEquals(row.get("username"), found.username());
        assertEquals(row.get("created_at"), Rows.format(found.createdAt()));
    }

    @Test
    void findByIdOfMissingUserThrowsNotFound() {
        assertThrows(NotFoundException.class, () -> users.findById(999));
    }

    @Test
    void findByUsernameFindsOnlyTheMatchingUser() {
        users.insert("liisa");
        long meelis = users.insert("meelis").id();

        assertEquals(meelis, users.findByUsername("meelis").orElseThrow().id());
    }

    @Test
    void findByUsernameWithUnknownOrNullNameIsEmpty() {
        users.insert("liisa");

        assertEquals(Optional.empty(), users.findByUsername("nobody"));
        assertEquals(Optional.empty(), users.findByUsername(null));
    }

    @Test
    void findFirstIsEmptyOnAFreshDatabase() {
        assertEquals(Optional.empty(), users.findFirst());
    }

    @Test
    void findFirstReturnsTheOldestAccount() {
        long owner = users.insert("liisa").id();
        users.insert("meelis");

        assertEquals(owner, users.findFirst().orElseThrow().id());
    }

    // ---------- constraints ----------

    @Test
    void duplicateUsernameThrowsUniqueViolation() throws SQLException {
        users.insert("liisa");

        assertThrows(UniqueViolationException.class, () -> users.insert("liisa"));
        assertEquals(1, count("users"));
    }

    @Test
    void missingUsernameThrowsNotNullViolation() throws SQLException {
        assertThrows(NotNullViolationException.class, () -> users.insert(null));
        assertEquals(0, count("users"));
    }

    // ---------- mapping ----------

    @Test
    void rowWithMalformedTimestampThrowsMappingException() throws SQLException {
        long id = users.insert("liisa").id();
        exec("UPDATE users SET created_at = 'not a date' WHERE id = " + id);

        assertThrows(MappingException.class, () -> users.findById(id));
    }
}
