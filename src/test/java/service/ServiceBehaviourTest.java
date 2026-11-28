package service;

import domain.Item;
import domain.Rental;
import domain.User;
import exception.BusinessRuleException;
import infrastructure.Database;
import org.junit.jupiter.api.Test;
import repository.sqlite.SqliteUserRepository;
import support.ServiceTestBase;

import java.sql.SQLException;

import static org.junit.jupiter.api.Assertions.*;

class ServiceBehaviourTest extends ServiceTestBase {

    // ---------- state transitions ----------

    @Test
    void firstLaunchCreatesUserAndSecondLaunchLoadsSameAccount() throws SQLException {
        assertTrue(userService.loadOwner().isEmpty());

        User created = userService.createOwner("denis");
        assertEquals(1, count("users"));

        db.close();
        try (Database reopened = new Database(dbPath())) {
            UserService secondRun = new UserService(new SqliteUserRepository(reopened));

            User loaded = secondRun.loadOwner().orElseThrow();

            assertEquals(created.id(), loaded.id());
            assertEquals("denis", loaded.username());
        }
    }

    @Test
    void listingSetsItemToAvailable() throws SQLException {
        User owner = users.insert("owner");
        session.login(owner);

        Item item = itemService.listItem("Ladder", "Aluminium", 10);

        assertEquals("available", itemStatus(item.id()));
    }

    @Test
    void recordingRentalSetsItemToRented() throws SQLException {
        long itemId = availableItem();

        rentAs("Anna", itemId, 3);

        assertEquals("rented", itemStatus(itemId));
        assertEquals(1, count("rentals"));
    }

    @Test
    void confirmingReturnSetsItemBackToAvailable() throws SQLException {
        long itemId = availableItem();
        Rental rental = rentAs("Anna", itemId, 3);

        rentalService.confirmReturn(rental.id());

        assertEquals("available", itemStatus(itemId));
    }

    @Test
    void confirmingReturnKeepsItemUnlistedWhenDelistedWhileOut() throws SQLException {
        long itemId = availableItem();
        Rental rental = rentAs("Anna", itemId, 3);
        itemService.delist(itemId);
        assertEquals("unlisted", itemStatus(itemId));

        rentalService.confirmReturn(rental.id());

        assertEquals("unlisted", itemStatus(itemId));
    }

    // ---------- business rules ----------

    @Test
    void alreadyRentedItemCannotBeRentedAgain() throws SQLException {
        long itemId = availableItem();
        rentAs("Anna", itemId, 3);

        assertThrows(BusinessRuleException.class, () -> rentAs("Bob", itemId, 2));

        assertEquals(1, count("rentals"));
        assertEquals("rented", itemStatus(itemId));
    }

    @Test
    void delistedItemCannotBeSelectedForRental() throws SQLException {
        long itemId = availableItem();
        itemService.delist(itemId);

        assertThrows(BusinessRuleException.class, () -> rentAs("Anna", itemId, 2));

        assertEquals(0, count("rentals"));
        assertEquals("unlisted", itemStatus(itemId));
    }

    @Test
    void sameRenterCanRentSeveralItems() throws SQLException {
        long first = availableItem();
        long second = items.insert(users.findFirst().orElseThrow().id(), "Drill", "Cordless", 8).id();

        Rental firstRental = rentAs("Anna", first, 2);
        Rental secondRental = rentAs("Anna", second, 4);

        long annaId = users.findByUsername("Anna").orElseThrow().id();
        assertEquals(annaId, renterOf(firstRental));
        assertEquals(annaId, renterOf(secondRental));
        assertEquals(2, count("rentals"));
        assertEquals(2, count("users")); // owner + Anna, nobody else was created
    }

    @Test
    void endTimeIsStartTimePlusDaysEntered() {
        long itemId = availableItem();

        Rental recorded = rentAs("Anna", itemId, 5);
        Rental stored = rentals.findById(recorded.id()); // read back from the SQLite file

        assertEquals(NOW, stored.start());
        assertEquals(NOW.plusDays(5), stored.end());
    }

    // ---------- helpers ----------

    /** Owner "owner" plus one available item, created straight through the repositories. */
    private long availableItem() {
        User owner = users.insert("owner");
        session.login(owner);
        return items.insert(owner.id(), "Ladder", "Aluminium", 10).id();
    }

    private long renterOf(Rental rental) throws SQLException {
        return ((Number) row("SELECT renter_id FROM rentals WHERE rental_id = ?", rental.id()).get("renter_id")).longValue();
    }
}