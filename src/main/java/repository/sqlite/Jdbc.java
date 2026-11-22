package repository.sqlite;

import exception.ConstraintViolationException;
import exception.RepositoryException;
import infrastructure.AppLogger;
import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Statement;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.Map;

/** Runs prepared statements for the repositories; every SQLException leaves here as a typed exception. */
final class Jdbc {

    @FunctionalInterface
    interface Binder {
        void bind(PreparedStatement ps) throws SQLException;
    }

    @FunctionalInterface
    interface Mapper<T> {
        T map(ResultSet rs) throws SQLException;
    }

    private final Connection connection;

    Jdbc(Connection connection) {
        this.connection = connection;
    }

    <T> List<T> list(String action, String sql, Binder binder, Mapper<T> mapper) {
        try (PreparedStatement ps = connection.prepareStatement(sql)) {
            binder.bind(ps);
            try (ResultSet rs = ps.executeQuery()) {
                List<T> rows = new ArrayList<>();
                while (rs.next()) rows.add(mapper.map(rs));
                return rows;
            }
        } catch (SQLException e) {
            throw failure(action, e);
        } catch (RepositoryException e) {
            AppLogger.get().error("db.mapping", Map.of("op", action, "error", e.getClass().getSimpleName()));
            throw e;
        }
    }

    <T> Optional<T> first(String action, String sql, Binder binder, Mapper<T> mapper) {
        return list(action, sql, binder, mapper).stream().findFirst();
    }

    /** Runs an INSERT and returns the generated row id. */
    long insert(String action, String sql, Binder binder) {
        try (PreparedStatement ps = connection.prepareStatement(sql, Statement.RETURN_GENERATED_KEYS)) {
            binder.bind(ps);
            ps.executeUpdate();
            try (ResultSet keys = ps.getGeneratedKeys()) {
                keys.next();
                return keys.getLong(1);
            }
        } catch (SQLException e) {
            throw failure(action, e);
        }
    }

    /** Runs an UPDATE and returns how many rows it changed. */
    int update(String action, String sql, Binder binder) {
        try (PreparedStatement ps = connection.prepareStatement(sql)) {
            binder.bind(ps);
            return ps.executeUpdate();
        } catch (SQLException e) {
            throw failure(action, e);
        }
    }

    private RepositoryException failure(String operation, SQLException cause) {
        RepositoryException error = SqlErrors.translate(operation, cause);
        Map<String, String> context = Map.of("op", operation, "error", error.getClass().getSimpleName());
        if (error instanceof ConstraintViolationException) AppLogger.get().warn("db.query", context);
        else AppLogger.get().error("db.query", context);
        return error;
    }
}
