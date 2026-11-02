package repository.sqlite;

import exception.CheckViolationException;
import exception.ConstraintViolationException;
import exception.DatabaseConnectionException;
import exception.ForeignKeyViolationException;
import exception.NotNullViolationException;
import exception.RepositoryException;
import exception.UniqueViolationException;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.EnumSource;
import org.sqlite.SQLiteErrorCode;
import org.sqlite.SQLiteException;

import java.sql.SQLException;

import static org.junit.jupiter.api.Assertions.*;

class SqlErrorsTest {

    @ParameterizedTest
    @EnumSource(value = SQLiteErrorCode.class, names = {"SQLITE_CONSTRAINT_UNIQUE", "SQLITE_CONSTRAINT_PRIMARYKEY"})
    void uniqueAndPrimaryKeyBecomeUniqueViolation(SQLiteErrorCode code) {
        assertExactly(UniqueViolationException.class, code);
    }

    @Test
    void foreignKeyBecomesForeignKeyViolation() {
        assertExactly(ForeignKeyViolationException.class, SQLiteErrorCode.SQLITE_CONSTRAINT_FOREIGNKEY);
    }

    @Test
    void notNullBecomesNotNullViolation() {
        assertExactly(NotNullViolationException.class, SQLiteErrorCode.SQLITE_CONSTRAINT_NOTNULL);
    }

    @Test
    void checkBecomesCheckViolation() {
        assertExactly(CheckViolationException.class, SQLiteErrorCode.SQLITE_CONSTRAINT_CHECK);
    }

    @ParameterizedTest
    @EnumSource(value = SQLiteErrorCode.class, names = {"SQLITE_CONSTRAINT", "SQLITE_CONSTRAINT_TRIGGER"})
    void otherConstraintsBecomeGenericConstraintViolation(SQLiteErrorCode code) {
        assertExactly(ConstraintViolationException.class, code);
    }

    @ParameterizedTest
    @EnumSource(value = SQLiteErrorCode.class, names = {"SQLITE_CANTOPEN", "SQLITE_NOTADB", "SQLITE_CORRUPT",
            "SQLITE_READONLY", "SQLITE_PERM", "SQLITE_IOERR", "SQLITE_IOERR_READ"})
    void fileProblemsBecomeDatabaseConnectionException(SQLiteErrorCode code) {
        assertExactly(DatabaseConnectionException.class, code);
    }

    @Test
    void driverErrorWithoutResultCodeBecomesDatabaseConnectionException() {
        RepositoryException e = SqlErrors.translate("load user", new SQLException("database connection closed"));

        assertEquals(DatabaseConnectionException.class, e.getClass());
    }

    @Test
    void anyOtherErrorBecomesRepositoryException() {
        assertExactly(RepositoryException.class, SQLiteErrorCode.SQLITE_BUSY);
    }

    @Test
    void messageNamesTheActionAndKeepsTheCause() {
        SQLiteException cause = new SQLiteException("UNIQUE constraint failed: users.username",
                SQLiteErrorCode.SQLITE_CONSTRAINT_UNIQUE);

        RepositoryException e = SqlErrors.translate("insert user", cause);

        assertTrue(e.getMessage().startsWith("insert user: "));
        assertTrue(e.getMessage().contains("users.username"));
        assertSame(cause, e.getCause());
    }

    private static void assertExactly(Class<? extends RepositoryException> expected, SQLiteErrorCode code) {
        RepositoryException e = SqlErrors.translate("action", new SQLiteException("boom", code));
        assertEquals(expected, e.getClass());
    }
}
