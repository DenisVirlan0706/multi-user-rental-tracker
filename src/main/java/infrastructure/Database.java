package infrastructure;

import exception.DatabaseConnectionException;

import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.sql.Connection;
import java.sql.DriverManager;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Statement;
import java.util.Arrays;
import java.util.List;
import java.util.Objects;
import java.util.Map;
import java.util.stream.Collectors;

/** Owns the single SQLite connection of the app: opens the file, enables foreign keys, creates the tables. */
public class Database implements AutoCloseable {
    private static final String SCHEMA_RESOURCE = "/schema.sql";

    @FunctionalInterface
    private interface Step<T> {
        T run() throws SQLException, IOException;
    }

    private final Connection connection;

    public Database(String path) {
        connection = guard("open", "Cannot open database '" + path + "'",
                () -> DriverManager.getConnection("jdbc:sqlite:" + path));
        try {
            guard("initialise", "Cannot initialise database '" + path + "'", () -> {
                execute("PRAGMA foreign_keys = ON");
                for (String statement : schemaStatements()) execute(statement);
                migrateUsers();
                return null;
            });
            AppLogger.get().info("db.opened", Map.of());
        } catch (DatabaseConnectionException e) {
            close();
            throw e;
        }
    }

    public Connection connection() {
        return connection;
    }

    @Override
    public void close() {
        guard("close", "Cannot close database", () -> {
            if (!connection.isClosed()) {
                connection.close();
                AppLogger.get().info("db.closed", Map.of());
            }
            return null;
        });
    }

    private void execute(String sql) throws SQLException {
        try (Statement statement = connection.createStatement()) {
            statement.execute(sql);
        }
    }

    private void migrateUsers() throws SQLException {
        try (Statement statement = connection.createStatement();
             ResultSet columns = statement.executeQuery("PRAGMA table_info(users)")) {
            while (columns.next()) {
                if ("password_hash".equalsIgnoreCase(columns.getString("name"))) return;
            }
        }
        // Legacy accounts remain usable by the old menu until register/login is merged.
        execute("ALTER TABLE users ADD COLUMN password_hash TEXT");
    }

    private static List<String> schemaStatements() throws IOException {
        try (InputStream in = Objects.requireNonNull(Database.class.getResourceAsStream(SCHEMA_RESOURCE),
                "schema.sql missing from the classpath")) {
            String withoutComments = new String(in.readAllBytes(), StandardCharsets.UTF_8).lines()
                    .filter(line -> !line.trim().startsWith("--"))
                    .collect(Collectors.joining("\n"));
            return Arrays.stream(withoutComments.split(";\\s*"))
                    .map(String::trim)
                    .toList();
        }
    }

    private static <T> T guard(String operation, String message, Step<T> step) {
        try {
            return step.run();
        } catch (SQLException | IOException e) {
            AppLogger.get().error("db.connection", Map.of("op", operation, "error", e.getClass().getSimpleName()));
            throw new DatabaseConnectionException(message + ": " + e.getMessage(), e);
        }
    }
}
