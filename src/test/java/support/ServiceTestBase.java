package support;

import domain.Item;   // șterge importul dacă IntelliJ îl marchează ca nefolosit
import domain.Rental;
import domain.User;
import infrastructure.Database;            // <- ajustează pachetul dacă e altul
import infrastructure.PasswordHasher;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.io.TempDir;
import repository.sqlite.SqliteItemRepository;     // <- ajustează pachetul
import repository.sqlite.SqliteRentalRepository;   // <- ajustează pachetul
import repository.sqlite.SqliteUserRepository;     // <- ajustează pachetul
import service.*;

import java.nio.file.Path;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.ResultSetMetaData;
import java.sql.SQLException;
import java.time.Clock;
import java.time.LocalDateTime;
import java.time.ZoneOffset;
import java.util.LinkedHashMap;
import java.util.Map;
import domain.Rental;
import domain.User;

public abstract class ServiceTestBase {

    protected static final LocalDateTime NOW = LocalDateTime.of(2026, 1, 1, 12, 0);
    protected static final Clock CLOCK = Clock.fixed(NOW.toInstant(ZoneOffset.UTC), ZoneOffset.UTC);

    @TempDir
    protected Path dir;
    protected Database db;
    protected SqliteUserRepository users;
    protected SqliteItemRepository items;
    protected SqliteRentalRepository rentals;
    protected Session session;
    protected UserService userService;
    protected ItemService itemService;
    protected RentalService rentalService;
    protected AuthService authService;

    @BeforeEach
    protected void openDatabase() {
        db = new Database(dbPath());
        users = new SqliteUserRepository(db);
        items = new SqliteItemRepository(db);
        rentals = new SqliteRentalRepository(db);
        session = new Session();
        OwnershipChecker ownership = new OwnershipChecker(session);
        userService = new UserService(users);
        itemService = new ItemService(items, rentals, session, new ItemValidator(), ownership);
        rentalService = new RentalService(items, rentals, users, CLOCK, session, ownership);
        authService = new AuthService(users, new PasswordHasher(), session);
    }


    @AfterEach
    protected void closeDatabase() {
        db.close();
    }

    protected String dbPath() {
        return dir.resolve("test.db").toString();
    }

    /**
     * The single row returned by sql, column name to value; null when there is no row.
     */
    protected Map<String, Object> row(String sql, Object... params) throws SQLException {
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

    protected long count(String table) throws SQLException {
        return ((Number) row("SELECT COUNT(*) AS n FROM " + table).get("n")).longValue();
    }

    /**
     * Item status as stored in the file, read with raw SQL.
     */
    protected String itemStatus(long itemId) throws SQLException {
        return (String) row("SELECT status FROM listed_items WHERE item_id = ?", itemId).get("status");
    }
    protected Rental rentAs(String renterName, long itemId, int days) {
        User owner = session.getCurrentUser();
        User renter = users.findByUsername(renterName).orElseGet(() -> users.insert(renterName));
        session.login(renter);
        try {
            return rentalService.recordRental(itemId, days);
        } finally {
            session.login(owner);
        }
    }
}