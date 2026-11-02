package repository.sqlite;

import domain.Rental;
import domain.RentalStatus;
import exception.CheckViolationException;
import exception.ForeignKeyViolationException;
import exception.MappingException;
import exception.NotFoundException;
import exception.NotNullViolationException;
import exception.UniqueViolationException;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.sql.SQLException;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Map;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.*;

class SqliteRentalRepositoryTest extends RepositoryTestBase {

    private static final LocalDateTime START = LocalDateTime.of(2026, 6, 16, 14, 30);
    private static final LocalDateTime END = START.plusDays(3);

    private SqliteRentalRepository rentals;
    private SqliteItemRepository items;
    private long owner;
    private long renter;
    private long ladder;

    @BeforeEach
    void createRepositoriesAndData() {
        SqliteUserRepository users = new SqliteUserRepository(db);
        rentals = new SqliteRentalRepository(db);
        items = new SqliteItemRepository(db);
        owner = users.insert("liisa").id();
        renter = users.insert("meelis").id();
        ladder = items.insert(owner, "Ladder", "6-step aluminium ladder", 5).id();
    }

    // ---------- insert ----------

    @Test
    void insertStoresAnActiveRentalWithoutReturnTime() throws SQLException {
        Rental rental = rentals.insert(ladder, renter, START, END);

        Map<String, Object> row = row("SELECT * FROM rentals WHERE rental_id = ?", rental.id());
        assertEquals(ladder, ((Number) row.get("item_id")).longValue());
        assertEquals(renter, ((Number) row.get("renter_id")).longValue());
        assertEquals("2026-06-16 14:30:00", row.get("start_time"));
        assertEquals("2026-06-19 14:30:00", row.get("end_time"));
        assertNull(row.get("returned_at"));
        assertEquals("active", row.get("status"));
    }

    // ---------- find ----------

    @Test
    void findByIdReturnsTheStoredRow() throws SQLException {
        long id = rentals.insert(ladder, renter, START, END).id();

        Rental found = rentals.findById(id);

        Map<String, Object> row = row("SELECT * FROM rentals WHERE rental_id = ?", id);
        assertEquals(row.get("start_time"), Rows.format(found.start()));
        assertEquals(row.get("end_time"), Rows.format(found.end()));
        assertEquals(row.get("status"), found.status().dbValue());
        assertNull(found.returnedAt());
    }

    @Test
    void findByIdOfMissingRentalThrowsNotFound() {
        assertThrows(NotFoundException.class, () -> rentals.findById(999));
    }

    @Test
    void findActiveByOwnerReturnsOnlyActiveRentalsOfThatOwnerSoonestDueFirst() {
        long drill = items.insert(owner, "Drill", "Cordless drill", 8).id();
        long tent = items.insert(owner, "Tent", "Tent", 12).id();
        long otherOwner = new SqliteUserRepository(db).insert("kati").id();
        long kayak = items.insert(otherOwner, "Kayak", "Kayak", 20).id();

        long dueLast = rentals.insert(ladder, renter, START, START.plusDays(7)).id();
        long dueFirst = rentals.insert(drill, renter, START, START.plusDays(1)).id();
        long returned = rentals.insert(tent, renter, START, START.plusDays(2)).id();
        rentals.close(returned, START.plusDays(1));
        rentals.insert(kayak, renter, START, START.plusDays(1));

        List<Long> ids = rentals.findActiveByOwner(owner).stream().map(Rental::id).toList();

        assertEquals(List.of(dueFirst, dueLast), ids);
    }

    @Test
    void findActiveByOwnerOfUnknownOwnerIsEmpty() {
        rentals.insert(ladder, renter, START, END);

        assertEquals(List.of(), rentals.findActiveByOwner(999));
    }

    @Test
    void findActiveByItemFindsTheOpenRentalOnly() {
        long id = rentals.insert(ladder, renter, START, END).id();

        assertEquals(id, rentals.findActiveByItem(ladder).orElseThrow().id());

        rentals.close(id, END);

        assertEquals(Optional.empty(), rentals.findActiveByItem(ladder));
        assertEquals(Optional.empty(), rentals.findActiveByItem(999));
    }

    // ---------- update ----------

    @Test
    void closeMarksTheRentalClosedAndStampsTheReturnTime() throws SQLException {
        long id = rentals.insert(ladder, renter, START, END).id();

        rentals.close(id, START.plusDays(2));

        Map<String, Object> row = row("SELECT status, returned_at FROM rentals WHERE rental_id = ?", id);
        assertEquals("closed", row.get("status"));
        assertEquals("2026-06-18 14:30:00", row.get("returned_at"));
        assertEquals(1, count("rentals"));
        assertEquals(RentalStatus.CLOSED, rentals.findById(id).status());
    }

    @Test
    void closingAnAlreadyClosedRentalThrowsNotFoundAndKeepsTheFirstReturnTime() throws SQLException {
        long id = rentals.insert(ladder, renter, START, END).id();
        rentals.close(id, START.plusDays(2));

        assertThrows(NotFoundException.class, () -> rentals.close(id, START.plusDays(5)));
        assertEquals("2026-06-18 14:30:00",
                row("SELECT returned_at FROM rentals WHERE rental_id = ?", id).get("returned_at"));
    }

    @Test
    void closingAMissingRentalThrowsNotFound() {
        assertThrows(NotFoundException.class, () -> rentals.close(999, END));
    }

    // ---------- constraints ----------

    @Test
    void rentalOfNonExistentItemThrowsForeignKeyViolation() throws SQLException {
        assertThrows(ForeignKeyViolationException.class, () -> rentals.insert(999, renter, START, END));
        assertEquals(0, count("rentals"));
    }

    @Test
    void rentalToNonExistentRenterThrowsForeignKeyViolation() throws SQLException {
        assertThrows(ForeignKeyViolationException.class, () -> rentals.insert(ladder, 999, START, END));
        assertEquals(0, count("rentals"));
    }

    @Test
    void rentalWithoutStartTimeThrowsNotNullViolation() throws SQLException {
        assertThrows(NotNullViolationException.class, () -> rentals.insert(ladder, renter, null, END));
        assertEquals(0, count("rentals"));
    }

    @Test
    void rentalEndingBeforeItStartsThrowsCheckViolation() throws SQLException {
        assertThrows(CheckViolationException.class, () -> rentals.insert(ladder, renter, END, START));
        assertEquals(0, count("rentals"));
    }

    @Test
    void secondActiveRentalOfTheSameItemThrowsUniqueViolation() throws SQLException {
        rentals.insert(ladder, renter, START, END);

        assertThrows(UniqueViolationException.class, () -> rentals.insert(ladder, renter, START, END));
        assertEquals(1, count("rentals"));
    }

    // ---------- mapping ----------

    @Test
    void rowWithMalformedEndTimeThrowsMappingException() throws SQLException {
        long id = rentals.insert(ladder, renter, START, END).id();
        exec("UPDATE rentals SET end_time = 'soon' WHERE rental_id = " + id);

        assertThrows(MappingException.class, () -> rentals.findById(id));
    }
}
