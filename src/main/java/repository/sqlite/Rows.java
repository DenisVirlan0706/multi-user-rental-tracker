package repository.sqlite;

import exception.MappingException;

import java.sql.ResultSet;
import java.sql.SQLException;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.time.format.DateTimeParseException;
import java.util.function.Function;

/** Typed column readers: a value that doesn't fit its domain field throws MappingException instead of guessing. */
final class Rows {
    static final DateTimeFormatter TIMESTAMP = DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm:ss");

    private Rows() {}

    /** A null time is written as SQL NULL, so the NOT NULL rule reports it instead of a NullPointerException. */
    static String format(LocalDateTime time) {
        return time == null ? null : time.format(TIMESTAMP);
    }

    static String text(ResultSet rs, String column) throws SQLException {
        String value = rs.getString(column);
        if (value == null) throw new MappingException("Column '" + column + "' is unexpectedly NULL", null);
        return value;
    }

    static long longValue(ResultSet rs, String column) throws SQLException {
        Object value = rs.getObject(column);
        if (value instanceof Integer || value instanceof Long) return ((Number) value).longValue();
        throw new MappingException("Column '" + column + "' is not an integer: " + value, null);
    }

    static int intValue(ResultSet rs, String column) throws SQLException {
        long value = longValue(rs, column);
        try {
            return Math.toIntExact(value);
        } catch (ArithmeticException e) {
            throw new MappingException("Column '" + column + "' is out of int range: " + value, e);
        }
    }

    static LocalDateTime time(ResultSet rs, String column) throws SQLException {
        String value = text(rs, column);
        try {
            return LocalDateTime.parse(value, TIMESTAMP);
        } catch (DateTimeParseException e) {
            throw new MappingException("Column '" + column + "' is not a timestamp: " + value, e);
        }
    }

    static LocalDateTime optionalTime(ResultSet rs, String column) throws SQLException {
        return rs.getString(column) == null ? null : time(rs, column);
    }

    static <E extends Enum<E>> E status(ResultSet rs, String column, Function<String, E> fromDb) throws SQLException {
        String value = text(rs, column);
        try {
            return fromDb.apply(value);
        } catch (IllegalArgumentException e) {
            throw new MappingException("Column '" + column + "' has unknown status: " + value, e);
        }
    }
}
