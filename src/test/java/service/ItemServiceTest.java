package service;

import domain.Item;
import domain.ItemStatus;
import domain.Rental;
import domain.User;
import exception.BusinessRuleException;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.NullAndEmptySource;
import org.junit.jupiter.params.provider.ValueSource;
import support.ServiceTestBase;

import java.sql.SQLException;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.stream.Collectors;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class ItemServiceTest extends ServiceTestBase {

    private long ownerId;

    @BeforeEach
    void createOwner() {
        User owner = users.insert("owner");
        ownerId = owner.id();
        session.login(owner);
    }

    private User loginAs(String username) {
        User u = users.findByUsername(username).orElseGet(() -> users.insert(username));
        session.login(u);
        return u;
    }

    // ---------- listItem ----------

    @Test
    void listItemTrimsNameAndDescriptionAndStoresAvailableItem() throws SQLException {
        Item created = itemService.listItem("  Ladder  ", "  Aluminium  ", 10);

        Map<String, Object> stored = row("SELECT * FROM listed_items WHERE item_id = ?", created.id());
        assertEquals("Ladder", stored.get("item_name"));
        assertEquals("Aluminium", stored.get("description"));
        assertEquals(10, ((Number) stored.get("cost_per_day")).intValue());
        assertEquals(ownerId, ((Number) stored.get("owner_id")).longValue());
        assertEquals("available", stored.get("status"));
    }

    @ParameterizedTest
    @NullAndEmptySource
    @ValueSource(strings = {"   ", "\t"})
    void listItemRejectsBlankName(String name) throws SQLException {
        BusinessRuleException e = assertThrows(BusinessRuleException.class,
                () -> itemService.listItem(name, "Aluminium", 10));

        assertEquals("Item name cannot be empty.", e.getMessage());
        assertEquals(0, count("listed_items"));
    }

    @ParameterizedTest
    @NullAndEmptySource
    @ValueSource(strings = {"   ", "\t"})
    void listItemRejectsBlankDescription(String description) throws SQLException {
        BusinessRuleException e = assertThrows(BusinessRuleException.class,
                () -> itemService.listItem("Ladder", description, 10));

        assertEquals("Description cannot be empty.", e.getMessage());
        assertEquals(0, count("listed_items"));
    }

    @Test
    void listItemRejectsNegativeCost() throws SQLException {
        BusinessRuleException e = assertThrows(BusinessRuleException.class,
                () -> itemService.listItem("Ladder", "Aluminium", -1));

        assertEquals("Cost per day cannot be negative.", e.getMessage());
        assertEquals(0, count("listed_items"));
    }

    @Test
    void listItemAcceptsZeroCost() throws SQLException {
        itemService.listItem("Ladder", "Aluminium", 0);

        assertEquals(1, count("listed_items"));
    }

    @Test
    void listItemUsesLoggedInUserAsOwner() throws SQLException {
        User other = users.insert("other");
        session.login(other);

        Item created = itemService.listItem("Ladder", "Aluminium", 10);

        Map<String, Object> stored = row("SELECT owner_id FROM listed_items WHERE item_id = ?", created.id());
        assertEquals(other.id(), ((Number) stored.get("owner_id")).longValue());
    }

    @Test
    void listItemRejectsWhenNobodyLoggedIn() throws SQLException {
        session.logout();

        BusinessRuleException e = assertThrows(BusinessRuleException.class,
                () -> itemService.listItem("Ladder", "Aluminium", 10));

        assertEquals("You must be logged in.", e.getMessage());
        assertEquals(0, count("listed_items"));
    }

    // ---------- inventory / availableItems ----------

    @Test
    void inventoryReturnsOnlyTheOwnersItems() {
        long otherOwner = users.insert("other").id();
        items.insert(ownerId, "Ladder", "Aluminium", 10);
        items.insert(ownerId, "Drill", "Cordless", 8);
        items.insert(otherOwner, "Saw", "Hand saw", 5);

        List<Item> result = itemService.inventory();

        assertEquals(2, result.size());
        assertTrue(result.stream().allMatch(i -> i.ownerId() == ownerId));
    }

    @Test
    void availableItemsExcludesRentedAndUnlisted() {
        items.insert(ownerId, "Ladder", "Aluminium", 10);
        long rented = items.insert(ownerId, "Drill", "Cordless", 8).id();
        long unlisted = items.insert(ownerId, "Saw", "Hand saw", 5).id();
        items.updateStatus(rented, ItemStatus.RENTED);
        items.updateStatus(unlisted, ItemStatus.UNLISTED);

        List<Item> result = itemService.availableItems();

        assertEquals(1, result.size());
        assertEquals("Ladder", result.get(0).name());
    }

    // ---------- browseAvailable ----------

    @Test
    void browseAvailableRequiresLogin() {
        session.logout();

        assertThrows(BusinessRuleException.class, () -> itemService.browseAvailable());
    }

    @Test
    void browseAvailableShowsOtherUsersAvailableItems() {
        loginAs("alice");
        Item ladder = itemService.listItem("Ladder", "Long ladder", 5);
        Item drill = itemService.listItem("Drill", "Power drill", 7);
        Item saw = itemService.listItem("Saw", "Hand saw", 3);
        itemService.delist(saw.id()); // UNLISTED, must not show up

        loginAs("bob");
        Set<Long> ids = itemService.browseAvailable().stream()
                .map(Item::id).collect(Collectors.toSet());

        assertEquals(Set.of(ladder.id(), drill.id()), ids);
    }

    @Test
    void browseAvailableExcludesOwnItems() {
        loginAs("alice");
        itemService.listItem("Ladder", "Long ladder", 5);

        assertTrue(itemService.browseAvailable().isEmpty());
    }

    @Test
    void browseAvailableIncludesItemsFromSeveralOwners() {
        loginAs("alice");
        Item ladder = itemService.listItem("Ladder", "Long ladder", 5);
        loginAs("carol");
        Item tent = itemService.listItem("Tent", "Two person tent", 9);

        loginAs("bob");
        Set<Long> ids = itemService.browseAvailable().stream()
                .map(Item::id).collect(Collectors.toSet());

        assertEquals(Set.of(ladder.id(), tent.id()), ids);
    }

    @Test
    void browseAvailableHidesRentedItems() {
        loginAs("alice");
        Item ladder = itemService.listItem("Ladder", "Long ladder", 5);
        rentAs("bob", ladder.id(), 2); // ladder becomes RENTED

        loginAs("carol");
        assertTrue(itemService.browseAvailable().isEmpty());
    }

    // ---------- delist ----------

    @Test
    void delistMovesAvailableItemToUnlisted() throws SQLException {
        long id = items.insert(ownerId, "Ladder", "Aluminium", 10).id();

        itemService.delist(id);

        assertEquals("unlisted", itemStatus(id));
    }

    @Test
    void delistMovesRentedItemToUnlisted() throws SQLException {
        long id = items.insert(ownerId, "Ladder", "Aluminium", 10).id();
        rentAs("Anna", id, 2);

        itemService.delist(id);

        assertEquals("unlisted", itemStatus(id));
    }

    @Test
    void delistRejectsAlreadyUnlistedItem() throws SQLException {
        long id = items.insert(ownerId, "Ladder", "Aluminium", 10).id();
        itemService.delist(id);

        assertThrows(BusinessRuleException.class, () -> itemService.delist(id));

        assertEquals("unlisted", itemStatus(id));
    }

    @Test
    void delistRejectsItemOfAnotherOwner() throws SQLException {
        long otherId = users.insert("other").id();
        long id = items.insert(otherId, "Saw", "Hand saw", 5).id();

        BusinessRuleException e = assertThrows(BusinessRuleException.class, () -> itemService.delist(id));

        assertEquals("You can only modify your own items.", e.getMessage());
        assertEquals("available", itemStatus(id));
    }

    // ---------- relist ----------

    @Test
    void relistMovesUnlistedItemToAvailable() throws SQLException {
        long id = items.insert(ownerId, "Ladder", "Aluminium", 10).id();
        itemService.delist(id);

        itemService.relist(id);

        assertEquals("available", itemStatus(id));
    }

    @Test
    void relistRejectsItemStillOnActiveRental() throws SQLException {
        long id = items.insert(ownerId, "Ladder", "Aluminium", 10).id();
        Rental rental = rentAs("Anna", id, 2);
        itemService.delist(id); // delisted while out

        BusinessRuleException e = assertThrows(BusinessRuleException.class, () -> itemService.relist(id));

        assertEquals("'Ladder' is still out on a rental. Confirm the return first.", e.getMessage());
        assertEquals("unlisted", itemStatus(id));
        assertEquals("active", row("SELECT status FROM rentals WHERE rental_id = ?", rental.id()).get("status"));
    }

    @Test
    void relistRejectsItemThatIsAlreadyAvailable() throws SQLException {
        long id = items.insert(ownerId, "Ladder", "Aluminium", 10).id();

        assertThrows(BusinessRuleException.class, () -> itemService.relist(id));

        assertEquals("available", itemStatus(id));
    }

    @Test
    void relistRejectsItemOfAnotherOwner() throws SQLException {
        long otherId = users.insert("other").id();
        long id = items.insert(otherId, "Saw", "Hand saw", 5).id();
        items.updateStatus(id, ItemStatus.UNLISTED);

        BusinessRuleException e = assertThrows(BusinessRuleException.class, () -> itemService.relist(id));

        assertEquals("You can only modify your own items.", e.getMessage());
        assertEquals("unlisted", itemStatus(id));
    }
}