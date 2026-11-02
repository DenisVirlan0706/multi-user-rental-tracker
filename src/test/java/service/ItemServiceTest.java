package service;

import domain.Item;
import domain.ItemStatus;
import domain.Rental;
import domain.RentalStatus;
import exception.BusinessRuleException;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.NullAndEmptySource;
import org.junit.jupiter.params.provider.ValueSource;
import repository.ItemRepository;
import repository.RentalRepository;

import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.*;

class ItemServiceTest {

    private static final LocalDateTime NOW = LocalDateTime.of(2026, 1, 1, 12, 0);

    private FakeItemRepository items;
    private FakeRentalRepository rentals;
    private ItemService service;

    @BeforeEach
    void setUp() {
        items = new FakeItemRepository();
        rentals = new FakeRentalRepository();
        service = new ItemService(items, rentals);
    }

    // ---------- listItem ----------

    @Test
    void listItemTrimsNameAndDescriptionAndInserts() {
        Item created = service.listItem(5L, "  Ladder  ", "  Aluminium  ", 10);

        assertEquals(1, items.inserts.size());
        FakeItemRepository.Insert insert = items.inserts.get(0);
        assertEquals(5L, insert.ownerId());
        assertEquals("Ladder", insert.name());
        assertEquals("Aluminium", insert.description());
        assertEquals(10, insert.costPerDay());
        assertEquals("Ladder", created.name());
    }

    @ParameterizedTest
    @NullAndEmptySource
    @ValueSource(strings = {"   ", "\t"})
    void listItemRejectsBlankName(String name) {
        BusinessRuleException e = assertThrows(BusinessRuleException.class,
                () -> service.listItem(5L, name, "Aluminium", 10));

        assertEquals("Item name cannot be empty.", e.getMessage());
        assertTrue(items.inserts.isEmpty());
    }

    @ParameterizedTest
    @NullAndEmptySource
    @ValueSource(strings = {"   ", "\t"})
    void listItemRejectsBlankDescription(String description) {
        BusinessRuleException e = assertThrows(BusinessRuleException.class,
                () -> service.listItem(5L, "Ladder", description, 10));

        assertEquals("Description cannot be empty.", e.getMessage());
        assertTrue(items.inserts.isEmpty());
    }

    @Test
    void listItemRejectsNegativeCost() {
        BusinessRuleException e = assertThrows(BusinessRuleException.class,
                () -> service.listItem(5L, "Ladder", "Aluminium", -1));

        assertEquals("Cost per day cannot be negative.", e.getMessage());
        assertTrue(items.inserts.isEmpty());
    }

    @Test
    void listItemAcceptsZeroCost() {
        // Documents current behaviour: only negative prices are rejected.
        service.listItem(5L, "Ladder", "Aluminium", 0);

        assertEquals(1, items.inserts.size());
    }

    // ---------- inventory / availableItems ----------

    @Test
    void inventoryAsksRepositoryForOwnersItems() {
        items.stored.put(1L, itemWith(1L, ItemStatus.AVAILABLE, 5L));
        items.stored.put(2L, itemWith(2L, ItemStatus.RENTED, 5L));
        items.stored.put(3L, itemWith(3L, ItemStatus.AVAILABLE, 99L));

        List<Item> result = service.inventory(5L);

        assertEquals(2, result.size());
        assertTrue(result.stream().allMatch(i -> i.ownerId() == 5L));
    }

    @Test
    void availableItemsFiltersByAvailableStatus() {
        items.stored.put(1L, itemWith(1L, ItemStatus.AVAILABLE, 5L));
        items.stored.put(2L, itemWith(2L, ItemStatus.RENTED, 5L));
        items.stored.put(3L, itemWith(3L, ItemStatus.UNLISTED, 5L));

        List<Item> result = service.availableItems(5L);

        assertEquals(1, result.size());
        assertEquals(1L, result.get(0).id());
    }

    // ---------- delist ----------

    @ParameterizedTest
    @CsvSource({"AVAILABLE", "RENTED"})
    void delistMovesItemToUnlisted(ItemStatus from) {
        items.stored.put(1L, itemWith(1L, from, 5L));

        service.delist(1L);

        assertEquals(ItemStatus.UNLISTED, items.stored.get(1L).status());
    }

    @Test
    void delistRejectsAlreadyUnlistedItem() {
        items.stored.put(1L, itemWith(1L, ItemStatus.UNLISTED, 5L));

        assertThrows(BusinessRuleException.class, () -> service.delist(1L));
        assertTrue(items.statusUpdates.isEmpty());
    }

    // ---------- relist ----------

    @Test
    void relistMovesUnlistedItemToAvailableWhenNoActiveRental() {
        items.stored.put(1L, itemWith(1L, ItemStatus.UNLISTED, 5L));

        service.relist(1L);

        assertEquals(ItemStatus.AVAILABLE, items.stored.get(1L).status());
    }

    @Test
    void relistRejectsItemStillOnActiveRental() {
        items.stored.put(1L, itemWith(1L, ItemStatus.UNLISTED, 5L));
        rentals.active = Optional.of(activeRental(1L));

        BusinessRuleException e = assertThrows(BusinessRuleException.class, () -> service.relist(1L));

        assertEquals("'Ladder' is still out on a rental. Confirm the return first.", e.getMessage());
        assertTrue(items.statusUpdates.isEmpty());
    }

    @Test
    void relistRejectsItemThatIsAlreadyAvailable() {
        items.stored.put(1L, itemWith(1L, ItemStatus.AVAILABLE, 5L));

        assertThrows(BusinessRuleException.class, () -> service.relist(1L));
        assertTrue(items.statusUpdates.isEmpty());
    }

    // ---------- helpers ----------

    private static Item itemWith(long id, ItemStatus status, long ownerId) {
        return new Item(id, ownerId, "Ladder", "Aluminium", 10, status, NOW);
    }

    private static Rental activeRental(long itemId) {
        // Adjust RentalStatus.ACTIVE if your enum uses a different constant name.
        return new Rental(1L, itemId, 2L, NOW, NOW.plusDays(2), null, RentalStatus.ACTIVE);
    }

    /** In-memory fake: stores items in a map and records inserts and status updates. */
    private static class FakeItemRepository implements ItemRepository {
        record Insert(long ownerId, String name, String description, int costPerDay) {}

        final Map<Long, Item> stored = new HashMap<>();
        final List<Insert> inserts = new ArrayList<>();
        final List<Long> statusUpdates = new ArrayList<>();
        private long nextId = 100L;

        @Override
        public Item insert(long ownerId, String name, String description, int costPerDay) {
            inserts.add(new Insert(ownerId, name, description, costPerDay));
            Item item = new Item(nextId++, ownerId, name, description, costPerDay, ItemStatus.AVAILABLE, NOW);
            stored.put(item.id(), item);
            return item;
        }

        @Override
        public Item findById(long id) {
            return stored.get(id);
        }

        @Override
        public List<Item> findByOwner(long ownerId) {
            return stored.values().stream().filter(i -> i.ownerId() == ownerId).toList();
        }

        @Override
        public List<Item> findByOwnerAndStatus(long ownerId, ItemStatus status) {
            return stored.values().stream()
                    .filter(i -> i.ownerId() == ownerId && i.status() == status)
                    .toList();
        }

        @Override
        public void updateStatus(long itemId, ItemStatus status) {
            statusUpdates.add(itemId);
            stored.put(itemId, stored.get(itemId).withStatus(status));
        }
    }

    /** Fake rental repository: only findActiveByItem is used by ItemService. */
    private static class FakeRentalRepository implements RentalRepository {
        Optional<Rental> active = Optional.empty();

        @Override
        public Optional<Rental> findActiveByItem(long itemId) {
            return active;
        }

        @Override
        public Rental insert(long itemId, long renterId, LocalDateTime start, LocalDateTime end) {
            throw new UnsupportedOperationException();
        }

        @Override
        public Rental findById(long id) {
            throw new UnsupportedOperationException();
        }

        @Override
        public List<Rental> findActiveByOwner(long ownerId) {
            throw new UnsupportedOperationException();
        }

        @Override
        public void close(long rentalId, LocalDateTime returnedAt) {
            throw new UnsupportedOperationException();
        }
    }
}
