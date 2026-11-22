package repository.sqlite;
import java.util.Optional;
import domain.User;
import exception.NotFoundException;
import infrastructure.Database;
import repository.UserRepository;

import java.sql.ResultSet;
import java.sql.SQLException;
import java.util.Optional;

public class SqliteUserRepository implements UserRepository {
    private static final String SELECT = "SELECT id, username, created_at FROM users";

    private final Jdbc jdbc;

    public SqliteUserRepository(Database db) {
        this.jdbc = new Jdbc(db.connection());
    }

    @Override
    public User insert(String username) {
        long id = jdbc.insert("Insert user '" + username + "'",
                "INSERT INTO users (username) VALUES (?)",
                ps -> ps.setString(1, username));
        return findById(id);
    }

    @Override
    public User findById(long id) {
        return jdbc.first("Find user " + id, SELECT + " WHERE id = ?", ps -> ps.setLong(1, id), this::map)
                .orElseThrow(() -> new NotFoundException("User " + id + " not found"));
    }

    @Override
    public Optional<User> findByUsername(String username) {
        return jdbc.first("Find user '" + username + "'", SELECT + " WHERE username = ?",
                ps -> ps.setString(1, username), this::map);
    }

    /** The account created on first launch: the oldest user row. */
    @Override
    public Optional<User> findFirst() {
        return jdbc.first("Find first user", SELECT + " ORDER BY id LIMIT 1", ps -> {}, this::map);
    }

    private User map(ResultSet rs) throws SQLException {
        return new User(Rows.longValue(rs, "id"), Rows.text(rs, "username"), Rows.time(rs, "created_at"));
    }
    @Override
    public User insert(String username, String passwordHash) {
        throw new UnsupportedOperationException("To be implemented with password_hash column");
    }

    @Override
    public Optional<String> findPasswordHash(String username) {
        throw new UnsupportedOperationException("To be implemented with password_hash column");
    }
}
