package repository.sqlite;

import infrastructure.Database;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.io.TempDir;

import java.nio.file.Path;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.ResultSetMetaData;
import java.sql.SQLException;
import java.sql.Statement;
import java.util.LinkedHashMap;
import java.util.Map;

/** Fresh SQLite file per test (deleted with the temp dir) plus raw SQL helpers to check the database directly. */
abstract class RepositoryTestBase {

    @TempDir
    Path dir;
    Database db;

    @BeforeEach
    void openDatabase() {
        db = new Database(dir.resolve("test.db").toString());
    }

    @AfterEach
    void closeDatabase() {
        db.close();
    }

    /** The single row returned by {@code sql}, column name to value; null when there is no row. */
    Map<String, Object> row(String sql, Object... params) throws SQLException {
        try (PreparedStatement ps = db.connection().prepareStatement(sql)) {
            for (int i = 0; i < params.length; i++) ps.setObject(i + 1, params[i]);
            try (ResultSet rs = ps.executeQuery()) {
                if (!rs.next()) return null;
                ResultSetMetaData meta = rs.getMetaData();
                Map<String, Object> row = new LinkedHashMap<>();
                for (int c = 1; c <= meta.getColumnCount(); c++) row.put(meta.getColumnName(c), rs.getObject(c));
                return row;
            }
        }
    }

    long count(String table) throws SQLException {
        return ((Number) row("SELECT COUNT(*) AS n FROM " + table).get("n")).longValue();
    }

    /** Writes straight to the file, bypassing the repository, e.g. to plant a corrupted value. */
    void exec(String sql) throws SQLException {
        try (Statement st = db.connection().createStatement()) {
            st.executeUpdate(sql);
        }
    }
}
