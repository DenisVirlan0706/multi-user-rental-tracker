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
        assertNull(row.get("password_hash"));
        assertNotNull(LocalDateTime.parse((String) row.get("created_at"), Rows.TIMESTAMP));
        assertEquals(1, count("users"));
    }

    // ---------- find ----------

    @Test
    void insertWithHashStoresCredentialAndReturnsGeneratedUser() throws SQLException {
        String hash = new infrastructure.PasswordHasher().hash("Repository-demo-123");

        User user = users.insert("meelis", hash);

        assertTrue(user.id() > 0);
        Map<String, Object> stored = row("SELECT * FROM users WHERE id = ?", user.id());
        assertEquals("meelis", stored.get("username"));
        assertEquals(hash, stored.get("password_hash"));
        assertEquals(Optional.of(hash), users.findPasswordHash("meelis"));
        assertNotNull(user.createdAt());
        assertEquals(1, count("users"));
    }

    @Test
    void missingOrLegacyCredentialIsEmpty() {
        users.insert("liisa");

        assertEquals(Optional.empty(), users.findPasswordHash("nobody"));
        assertEquals(Optional.empty(), users.findPasswordHash("liisa"));
        assertEquals(Optional.empty(), users.findPasswordHash(null));
    }

    @Test
    void credentialQueriesTreatSqlMetacharactersAsData() throws SQLException {
        String username = "o'brien; DROP TABLE users; --";
        String hash = "hash' with ? and ;";
        users.insert(username, hash);

        assertEquals(Optional.of(hash), users.findPasswordHash(username));
        assertEquals(Optional.empty(), users.findPasswordHash("' OR 1=1 --"));
        assertEquals(1, count("users"));
    }

    @Test
    void credentialInsertStillEnforcesUniqueAndRequiredUsernames() throws SQLException {
        users.insert("liisa", "first-hash");

        assertThrows(UniqueViolationException.class, () -> users.insert("liisa", "second-hash"));
        assertThrows(NotNullViolationException.class, () -> users.insert(null, "hash"));
        assertEquals("first-hash", row("SELECT password_hash FROM users").get("password_hash"));
        assertEquals(1, count("users"));
    }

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
