package service;

import domain.Item;
import domain.ItemStatus;
import domain.Rental;
import domain.RentalStatus;
import domain.User;
import exception.BusinessRuleException;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.EnumSource;
import org.junit.jupiter.params.provider.NullAndEmptySource;
import org.junit.jupiter.params.provider.ValueSource;
import repository.ItemRepository;
import repository.RentalRepository;
import repository.UserRepository;

import java.time.Clock;
import java.time.LocalDateTime;
import java.time.ZoneOffset;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.*;

class RentalServiceTest {

    private static final LocalDateTime NOW = LocalDateTime.of(2026, 1, 1, 12, 0);
    private static final Clock CLOCK = Clock.fixed(NOW.toInstant(ZoneOffset.UTC), ZoneOffset.UTC);

    private FakeItemRepository items;
    private FakeUserRepository users;
    private FakeRentalRepository rentals;
    private RentalService service;

    @BeforeEach
    void setUp() {
        items = new FakeItemRepository();
        users = new FakeUserRepository();
        rentals = new FakeRentalRepository(items);
        service = new RentalService(items, rentals, users, CLOCK);
    }

    // ---------- recordRental: success ----------

    @Test
    void recordRentalCreatesRenterRentalAndMarksItemRented() {
        items.put(item(1L, "Ladder", ItemStatus.AVAILABLE, 5L));

        Rental rental = service.recordRental(1L, "Anna", 3);

        assertEquals(1L, rental.itemId());
        assertEquals(NOW, rental.start());
        assertEquals(NOW.plusDays(3), rental.end());
        assertEquals(RentalStatus.ACTIVE, rental.status());
        assertEquals(1, users.inserted.size());
        assertEquals("Anna", users.inserted.get(0));
        assertEquals(users.stored.get(0).id(), rental.renterId());
        assertEquals(ItemStatus.RENTED, items.stored.get(1L).status());
    }

    @Test
    void recordRentalReusesExistingRenterInsteadOfDuplicating() {
        items.put(item(1L, "Ladder", ItemStatus.AVAILABLE, 5L));
        users.stored.add(new User(42L, "Anna", NOW));

        Rental rental = service.recordRental(1L, "Anna", 2);

        assertTrue(users.inserted.isEmpty());
        assertEquals(42L, rental.renterId());
    }

    @Test
    void recordRentalTrimsRenterName() {
        items.put(item(1L, "Ladder", ItemStatus.AVAILABLE, 5L));

        service.recordRental(1L, "  Anna  ", 1);

        assertEquals("Anna", users.inserted.get(0));
    }

    // ---------- recordRental: validation ----------

    @ParameterizedTest
    @NullAndEmptySource
    @ValueSource(strings = {"   ", "\t"})
    void recordRentalRejectsBlankRenterName(String name) {
        items.put(item(1L, "Ladder", ItemStatus.AVAILABLE, 5L));

        BusinessRuleException e = assertThrows(BusinessRuleException.class,
                () -> service.recordRental(1L, name, 2));

        assertEquals("Renter name cannot be empty.", e.getMessage());
        assertNothingWritten();
    }

    @ParameterizedTest
    @ValueSource(ints = {0, -1, -10})
    void recordRentalRejectsDurationBelowOneDay(int days) {
        items.put(item(1L, "Ladder", ItemStatus.AVAILABLE, 5L));

        BusinessRuleException e = assertThrows(BusinessRuleException.class,
                () -> service.recordRental(1L, "Anna", days));

        assertEquals("Duration must be at least 1 day.", e.getMessage());
        assertNothingWritten();
    }

    @ParameterizedTest
    @EnumSource(value = ItemStatus.class, names = {"RENTED", "UNLISTED"})
    void recordRentalRejectsItemThatIsNotAvailable(ItemStatus status) {
        items.put(item(1L, "Ladder", status, 5L));

        BusinessRuleException e = assertThrows(BusinessRuleException.class,
                () -> service.recordRental(1L, "Anna", 2));

        assertEquals("'Ladder' is not available for rent (status: " + status.dbValue() + ").", e.getMessage());
        assertNothingWritten();
    }

    // ---------- activeRentals ----------

    @Test
    void activeRentalsAreSortedBySoonestDueDateAndMappedToViews() {
        items.put(item(1L, "Ladder", ItemStatus.RENTED, 5L));
        items.put(item(2L, "Drill", ItemStatus.RENTED, 5L));
        users.stored.add(new User(1L, "anna", NOW));
        users.stored.add(new User(2L, "bob", NOW));
        rentals.add(10L, 1L, 1L, NOW.plusDays(5), RentalStatus.ACTIVE);  // Ladder, due later
        rentals.add(11L, 2L, 2L, NOW.plusDays(1), RentalStatus.ACTIVE);  // Drill, due sooner

        List<RentalView> views = service.activeRentals(5L);

        assertEquals(2, views.size());
        assertEquals(11L, views.get(0).rentalId());
        assertEquals("Drill", views.get(0).itemName());
        assertEquals("bob", views.get(0).renterUsername());
        assertEquals(NOW.plusDays(1), views.get(0).end());
        assertEquals(RentalStatus.ACTIVE, views.get(0).status());
        assertEquals(10L, views.get(1).rentalId());
        assertEquals("Ladder", views.get(1).itemName());
    }

    @Test
    void activeRentalsExcludeClosedRentalsAndOtherOwnersItems() {
        items.put(item(1L, "Ladder", ItemStatus.RENTED, 5L));
        items.put(item(2L, "Drill", ItemStatus.AVAILABLE, 5L));
        items.put(item(3L, "Saw", ItemStatus.RENTED, 99L));
        users.stored.add(new User(1L, "anna", NOW));
        rentals.add(10L, 1L, 1L, NOW.plusDays(2), RentalStatus.ACTIVE);
        rentals.add(11L, 2L, 1L, NOW.plusDays(2), RentalStatus.CLOSED);
        rentals.add(12L, 3L, 1L, NOW.plusDays(2), RentalStatus.ACTIVE);

        List<RentalView> views = service.activeRentals(5L);

        assertEquals(1, views.size());
        assertEquals(10L, views.get(0).rentalId());
    }

    @Test
    void activeRentalsIsEmptyWhenNothingIsRentedOut() {
        assertTrue(service.activeRentals(5L).isEmpty());
    }

    // ---------- confirmReturn ----------

    @Test
    void confirmReturnClosesRentalAndMakesRentedItemAvailable() {
        items.put(item(1L, "Ladder", ItemStatus.RENTED, 5L));
        rentals.add(10L, 1L, 1L, NOW.plusDays(2), RentalStatus.ACTIVE);

        service.confirmReturn(10L);

        assertEquals(List.of(10L), rentals.closedIds);
        assertEquals(NOW, rentals.stored.get(10L).returnedAt());
        assertEquals(RentalStatus.CLOSED, rentals.stored.get(10L).status());
        assertEquals(ItemStatus.AVAILABLE, items.stored.get(1L).status());
    }

    @Test
    void confirmReturnKeepsItemUnlistedWhenItWasDelistedWhileOut() {
        items.put(item(1L, "Ladder", ItemStatus.UNLISTED, 5L));
        rentals.add(10L, 1L, 1L, NOW.plusDays(2), RentalStatus.ACTIVE);

        service.confirmReturn(10L);

        assertEquals(List.of(10L), rentals.closedIds);
        assertEquals(ItemStatus.UNLISTED, items.stored.get(1L).status());
        assertTrue(items.statusUpdates.isEmpty());
    }

    @Test
    void confirmReturnRejectsAlreadyClosedRental() {
        items.put(item(1L, "Ladder", ItemStatus.AVAILABLE, 5L));
        rentals.add(10L, 1L, 1L, NOW.minusDays(1), RentalStatus.CLOSED);

        BusinessRuleException e = assertThrows(BusinessRuleException.class,
                () -> service.confirmReturn(10L));

        assertEquals("This rental is already closed.", e.getMessage());
        assertTrue(rentals.closedIds.isEmpty());
        assertTrue(items.statusUpdates.isEmpty());
    }

    // ---------- helpers ----------

    private void assertNothingWritten() {
        assertTrue(users.inserted.isEmpty());
        assertTrue(rentals.inserted.isEmpty());
        assertTrue(items.statusUpdates.isEmpty());
    }

    private static Item item(long id, String name, ItemStatus status, long ownerId) {
        return new Item(id, ownerId, name, "Description", 10, status, NOW);
    }

    // ---------- fakes ----------

    private static class FakeItemRepository implements ItemRepository {
        final Map<Long, Item> stored = new HashMap<>();
        final List<Long> statusUpdates = new ArrayList<>();

        void put(Item item) {
            stored.put(item.id(), item);
        }

        @Override
        public Item findById(long id) {
            return stored.get(id);
        }

        @Override
        public void updateStatus(long itemId, ItemStatus status) {
            statusUpdates.add(itemId);
            stored.put(itemId, stored.get(itemId).withStatus(status));
        }

        @Override
        public Item insert(long ownerId, String name, String description, int costPerDay) {
            throw new UnsupportedOperationException();
        }

        @Override
        public List<Item> findByOwner(long ownerId) {
            throw new UnsupportedOperationException();
        }

        @Override
        public List<Item> findByOwnerAndStatus(long ownerId, ItemStatus status) {
            throw new UnsupportedOperationException();
        }
    }

    private static class FakeUserRepository implements UserRepository {
        final List<User> stored = new ArrayList<>();
        final List<String> inserted = new ArrayList<>();

        @Override
        public User insert(String username) {
            inserted.add(username);
            User user = new User(stored.size() + 1L, username, NOW);
            stored.add(user);
            return user;
        }

        @Override
        public User findById(long id) {
            return stored.stream().filter(u -> u.id() == id).findFirst().orElse(null);
        }

        @Override
        public Optional<User> findByUsername(String username) {
            return stored.stream().filter(u -> u.username().equals(username)).findFirst();
        }

        @Override
        public Optional<User> findFirst() {
            return stored.stream().findFirst();
        }
    }

    /** Needs the item fake to know which rentals belong to which owner. */
    private static class FakeRentalRepository implements RentalRepository {
        final Map<Long, Rental> stored = new HashMap<>();
        final List<Rental> inserted = new ArrayList<>();
        final List<Long> closedIds = new ArrayList<>();
        private final FakeItemRepository items;
        private long nextId = 1L;

        FakeRentalRepository(FakeItemRepository items) {
            this.items = items;
        }

        void add(long id, long itemId, long renterId, LocalDateTime end, RentalStatus status) {
            stored.put(id, new Rental(id, itemId, renterId, NOW, end, null, status));
        }

        @Override
        public Rental insert(long itemId, long renterId, LocalDateTime start, LocalDateTime end) {
            Rental rental = new Rental(nextId++, itemId, renterId, start, end, null, RentalStatus.ACTIVE);
            inserted.add(rental);
            stored.put(rental.id(), rental);
            return rental;
        }

        @Override
        public Rental findById(long id) {
            return stored.get(id);
        }

        @Override
        public List<Rental> findActiveByOwner(long ownerId) {
            return stored.values().stream()
                    .filter(r -> r.status() == RentalStatus.ACTIVE)
                    .filter(r -> items.stored.get(r.itemId()).ownerId() == ownerId)
                    .toList();
        }

        @Override
        public Optional<Rental> findActiveByItem(long itemId) {
            return stored.values().stream()
                    .filter(r -> r.itemId() == itemId && r.status() == RentalStatus.ACTIVE)
                    .findFirst();
        }

        @Override
        public void close(long rentalId, LocalDateTime returnedAt) {
            closedIds.add(rentalId);
            Rental r = stored.get(rentalId);
            stored.put(rentalId, new Rental(r.id(), r.itemId(), r.renterId(), r.start(), r.end(),
                    returnedAt, RentalStatus.CLOSED));
        }
    }
}
