package repository.sqlite;

import domain.ItemStatus;
import exception.MappingException;
import infrastructure.Database;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.nio.file.Path;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Statement;
import java.time.LocalDateTime;

import static org.junit.jupiter.api.Assertions.*;

class RowsTest {

    @TempDir
    Path dir;
    private Database db;

    @FunctionalInterface
    private interface Read<T> {
        T from(ResultSet rs) throws SQLException;
    }

    @BeforeEach
    void open() {
        db = new Database(dir.resolve("test.db").toString());
    }

    @AfterEach
    void close() {
        db.close();
    }

    @Test
    void readsValidValues() throws SQLException {
        assertEquals("Ladder", select("'Ladder'", rs -> Rows.text(rs, "v")));
        assertEquals(Integer.valueOf(5), select("5", rs -> Rows.intValue(rs, "v")));
        assertEquals(Long.valueOf(7), select("7", rs -> Rows.longValue(rs, "v")));
        assertEquals(Long.valueOf(10_000_000_000L), select("10000000000", rs -> Rows.longValue(rs, "v")));
        assertEquals(LocalDateTime.of(2026, 6, 16, 14, 30),
                select("'2026-06-16 14:30:00'", rs -> Rows.time(rs, "v")));
        assertEquals(ItemStatus.RENTED, select("'rented'", rs -> Rows.status(rs, "v", ItemStatus::fromDb)));
    }

    @Test
    void optionalTimeIsNullForNullAndParsedOtherwise() throws SQLException {
        assertNull(select("NULL", rs -> Rows.optionalTime(rs, "v")));
        assertEquals(LocalDateTime.of(2026, 6, 19, 14, 30, 5),
                select("'2026-06-19 14:30:05'", rs -> Rows.optionalTime(rs, "v")));
    }

    @Test
    void formatWritesTheSameShapeTimeReads() {
        assertEquals("2026-06-16 14:30:00", Rows.format(LocalDateTime.of(2026, 6, 16, 14, 30, 0, 999)));
    }

    @Test
    void formatOfNullIsNull() {
        assertNull(Rows.format(null));
    }

    @Test
    void unexpectedNullThrowsMappingException() {
        assertThrows(MappingException.class, () -> select("NULL", rs -> Rows.text(rs, "v")));
    }

    @Test
    void textWhereAnIntegerBelongsThrowsMappingException() {
        assertThrows(MappingException.class, () -> select("'five'", rs -> Rows.longValue(rs, "v")));
    }

    @Test
    void integerTooLargeForIntThrowsMappingException() {
        assertThrows(MappingException.class, () -> select("10000000000", rs -> Rows.intValue(rs, "v")));
    }

    @Test
    void malformedTimestampThrowsMappingException() {
        assertThrows(MappingException.class, () -> select("'yesterday'", rs -> Rows.time(rs, "v")));
    }

    @Test
    void unknownStatusThrowsMappingException() {
        assertThrows(MappingException.class,
                () -> select("'lost'", rs -> Rows.status(rs, "v", ItemStatus::fromDb)));
    }

    private <T> T select(String expression, Read<T> read) throws SQLException {
        try (Statement st = db.connection().createStatement();
             ResultSet rs = st.executeQuery("SELECT " + expression + " AS v")) {
            rs.next();
            return read.from(rs);
        }
    }
}
