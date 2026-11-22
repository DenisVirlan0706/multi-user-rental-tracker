package repository.sqlite;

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
        return insert(username, null);
    }

    @Override
    public User insert(String username, String passwordHash) {
        long id = jdbc.insert("Insert user '" + username + "'",
                "INSERT INTO users (username, password_hash) VALUES (?, ?)",
                ps -> {
                    ps.setString(1, username);
                    ps.setString(2, passwordHash);
                });
        return findById(id);
    }

    @Override
    public Optional<String> findPasswordHash(String username) {
        return jdbc.first("Find user credential",
                "SELECT password_hash FROM users WHERE username = ? AND password_hash IS NOT NULL",
                ps -> ps.setString(1, username), rs -> rs.getString("password_hash"));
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
}
