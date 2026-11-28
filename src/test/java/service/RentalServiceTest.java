package service;

import domain.Item;
import domain.Rental;
import domain.RentalStatus;
import domain.User;
import exception.BusinessRuleException;
import exception.NotFoundException;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import support.ServiceTestBase;

import java.sql.SQLException;
import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class RentalServiceTest extends ServiceTestBase {

    private long ownerId;

    @BeforeEach
    void createOwner() {
        User owner = users.insert("owner");
        ownerId = owner.id();
        session.login(owner);
    }

    // ---------- recordRental ----------

    @Test
    void recordRentalStoresActiveRentalForNewRenter() throws SQLException {
        long itemId = newItem("Ladder");

        Rental rental = rentAs("Anna", itemId, 3);

        Map<String, Object> stored = row("SELECT * FROM rentals WHERE rental_id = ?", rental.id());
        assertEquals(itemId, ((Number) stored.get("item_id")).longValue());
        assertEquals("active", stored.get("status"));
        assertNull(stored.get("returned_at"));
        assertEquals("Anna", row("SELECT username FROM users WHERE id = ?", stored.get("renter_id")).get("username"));
        assertEquals("rented", itemStatus(itemId));
    }

    @Test
    void recordRentalStoresLoggedInUserAsRenter() throws SQLException {
        long itemId = newItem("Ladder");

        Rental rental = rentAs("anna", itemId, 2);

        long annaId = users.findByUsername("anna").orElseThrow().id();
        assertEquals(annaId, ((Number) row("SELECT renter_id FROM rentals WHERE rental_id = ?",
                rental.id()).get("renter_id")).longValue());
    }

    @ParameterizedTest
    @ValueSource(ints = {0, -1, -10})
    void recordRentalRejectsDurationBelowOneDay(int days) throws SQLException {
        long itemId = newItem("Ladder");

        BusinessRuleException e = assertThrows(BusinessRuleException.class,
                () -> rentalService.recordRental(itemId, days));

        assertEquals("Duration must be at least 1 day.", e.getMessage());
        assertNothingWritten(itemId);
    }

    @Test
    void recordRentalRejectsRentedItem() throws SQLException {
        long itemId = newItem("Ladder");
        rentAs("Anna", itemId, 2);

        BusinessRuleException e = assertThrows(BusinessRuleException.class,
                () -> rentAs("Bob", itemId, 2));

        assertEquals("'Ladder' is not available for rent (status: rented).", e.getMessage());
        assertEquals(1, count("rentals"));
    }

    @Test
    void recordRentalRejectsUnlistedItem() throws SQLException {
        long itemId = newItem("Ladder");
        itemService.delist(itemId);

        BusinessRuleException e = assertThrows(BusinessRuleException.class,
                () -> rentAs("Anna", itemId, 2));

        assertEquals("'Ladder' is not available for rent (status: unlisted).", e.getMessage());
        assertEquals(0, count("rentals"));
    }

    @Test
    void recordRentalFailsForUnknownItem() throws SQLException {
        assertThrows(NotFoundException.class, () -> rentalService.recordRental(999L, 2));

        assertEquals(0, count("rentals"));
    }

    @Test
    void recordRentalRejectsOwnItem() throws SQLException {
        long itemId = newItem("Ladder");

        BusinessRuleException e = assertThrows(BusinessRuleException.class,
                () -> rentalService.recordRental(itemId, 2));

        assertEquals("You cannot rent your own item.", e.getMessage());
        assertEquals(0, count("rentals"));
    }

    @Test
    void recordRentalRejectsWhenNobodyLoggedIn() throws SQLException {
        long itemId = newItem("Ladder");
        session.logout();

        BusinessRuleException e = assertThrows(BusinessRuleException.class,
                () -> rentalService.recordRental(itemId, 2));

        assertEquals("You must be logged in.", e.getMessage());
        assertEquals(0, count("rentals"));
    }

    // ---------- activeRentals ----------

    @Test
    void activeRentalsAreSortedBySoonestDueDateAndMappedToViews() {
        long ladder = newItem("Ladder");
        long drill = newItem("Drill");
        rentAs("Anna", ladder, 5);
        rentAs("Bob", drill, 1);

        List<RentalView> views = rentalService.activeRentals();

        assertEquals(2, views.size());
        assertEquals("Drill", views.get(0).itemName());
        assertEquals("Bob", views.get(0).renterUsername());
        assertEquals(NOW, views.get(0).start());
        assertEquals(NOW.plusDays(1), views.get(0).end());
        assertEquals(RentalStatus.ACTIVE, views.get(0).status());
        assertEquals("Ladder", views.get(1).itemName());
        assertEquals("Anna", views.get(1).renterUsername());
    }

    @Test
    void activeRentalsExcludeClosedRentalsAndOtherOwnersItems() {
        long ladder = newItem("Ladder");
        long drill = newItem("Drill");
        long otherOwner = users.insert("other").id();
        long saw = items.insert(otherOwner, "Saw", "Hand saw", 5).id();
        rentAs("Anna", ladder, 2);
        Rental closed = rentAs("Bob", drill, 2);
        rentalService.confirmReturn(closed.id());
        rentAs("Carol", saw, 2);

        List<RentalView> views = rentalService.activeRentals();

        assertEquals(1, views.size());
        assertEquals("Ladder", views.get(0).itemName());
    }

    @Test
    void activeRentalsIsEmptyWhenNothingIsRentedOut() {
        newItem("Ladder");

        assertTrue(rentalService.activeRentals().isEmpty());
    }

    @Test
    void activeRentalsShowsOnlyTheLoggedInOwnersItems() {
        long mine = newItem("Ladder");
        rentAs("Anna", mine, 2);
        User other = users.insert("other");
        long theirs = items.insert(other.id(), "Saw", "Hand saw", 5).id();
        session.login(other);
        rentAs("Anna", theirs, 2);

        List<RentalView> result = rentalService.activeRentals();

        assertEquals(1, result.size());
        assertEquals("Saw", result.get(0).itemName());
    }

    // ---------- confirmReturn ----------

    @Test
    void confirmReturnClosesRentalAndMakesItemAvailable() throws SQLException {
        long itemId = newItem("Ladder");
        Rental rental = rentAs("Anna", itemId, 2);

        rentalService.confirmReturn(rental.id());

        Map<String, Object> stored = row("SELECT status, returned_at FROM rentals WHERE rental_id = ?", rental.id());
        assertEquals("closed", stored.get("status"));
        assertNotNull(stored.get("returned_at"));
        assertEquals("available", itemStatus(itemId));
    }

    @Test
    void confirmReturnKeepsItemUnlistedWhenDelistedWhileOut() throws SQLException {
        long itemId = newItem("Ladder");
        Rental rental = rentAs("Anna", itemId, 2);
        itemService.delist(itemId);

        rentalService.confirmReturn(rental.id());

        assertEquals("closed", row("SELECT status FROM rentals WHERE rental_id = ?", rental.id()).get("status"));
        assertEquals("unlisted", itemStatus(itemId));
    }

    @Test
    void confirmReturnRejectsAlreadyClosedRental() throws SQLException {
        long itemId = newItem("Ladder");
        Rental rental = rentAs("Anna", itemId, 2);
        rentalService.confirmReturn(rental.id());

        BusinessRuleException e = assertThrows(BusinessRuleException.class,
                () -> rentalService.confirmReturn(rental.id()));

        assertEquals("This rental is already closed.", e.getMessage());
        assertEquals("available", itemStatus(itemId));
    }

    @Test
    void confirmReturnRejectsNonOwner() throws SQLException {
        long itemId = newItem("Ladder");
        Rental rental = rentAs("Anna", itemId, 2);
        session.login(users.insert("other"));

        BusinessRuleException e = assertThrows(BusinessRuleException.class,
                () -> rentalService.confirmReturn(rental.id()));

        assertEquals("You can only modify your own items.", e.getMessage());
        assertEquals("active", row("SELECT status FROM rentals WHERE rental_id = ?", rental.id()).get("status"));
    }

    // ---------- helpers ----------

    private long newItem(String name) {
        Item item = items.insert(ownerId, name, "Description", 10);
        return item.id();
    }

    /** Nothing was written: no rental, no renter besides the owner, item still available. */
    private void assertNothingWritten(long itemId) throws SQLException {
        assertEquals(0, count("rentals"));
        assertEquals(1, count("users"));
        assertEquals("available", itemStatus(itemId));
    }
}