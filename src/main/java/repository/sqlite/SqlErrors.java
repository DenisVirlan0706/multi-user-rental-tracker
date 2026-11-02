package repository.sqlite;

import exception.CheckViolationException;
import exception.ConstraintViolationException;
import exception.DatabaseConnectionException;
import exception.ForeignKeyViolationException;
import exception.NotNullViolationException;
import exception.RepositoryException;
import exception.UniqueViolationException;
import org.sqlite.SQLiteErrorCode;
import org.sqlite.SQLiteException;

import java.sql.SQLException;
import java.util.Set;

/** Turns a driver SQLException into the typed exception that names what went wrong. */
final class SqlErrors {
    private static final int PRIMARY_CODE_MASK = 0xFF;
    private static final Set<Integer> CONNECTION_ERRORS = Set.of(
            SQLiteErrorCode.SQLITE_CANTOPEN.code,
            SQLiteErrorCode.SQLITE_NOTADB.code,
            SQLiteErrorCode.SQLITE_CORRUPT.code,
            SQLiteErrorCode.SQLITE_READONLY.code,
            SQLiteErrorCode.SQLITE_PERM.code,
            SQLiteErrorCode.SQLITE_IOERR.code);

    private SqlErrors() {}

    static RepositoryException translate(String action, SQLException e) {
        String message = action + ": " + e.getMessage();
        // Engine errors arrive as SQLiteException; a plain SQLException comes from the driver itself,
        // e.g. "database connection closed".
        if (!(e instanceof SQLiteException sqlite)) return new DatabaseConnectionException(message, e);

        SQLiteErrorCode code = sqlite.getResultCode();
        return switch (code) {
            case SQLITE_CONSTRAINT_UNIQUE, SQLITE_CONSTRAINT_PRIMARYKEY -> new UniqueViolationException(message, e);
            case SQLITE_CONSTRAINT_FOREIGNKEY -> new ForeignKeyViolationException(message, e);
            case SQLITE_CONSTRAINT_NOTNULL -> new NotNullViolationException(message, e);
            case SQLITE_CONSTRAINT_CHECK -> new CheckViolationException(message, e);
            default -> byPrimaryCode(code.code & PRIMARY_CODE_MASK, message, e);
        };
    }

    private static RepositoryException byPrimaryCode(int primary, String message, SQLException e) {
        if (primary == SQLiteErrorCode.SQLITE_CONSTRAINT.code) return new ConstraintViolationException(message, e);
        if (CONNECTION_ERRORS.contains(primary)) return new DatabaseConnectionException(message, e);
        return new RepositoryException(message, e);
    }
}
