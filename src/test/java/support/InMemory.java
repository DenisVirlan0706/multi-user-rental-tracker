package support;

import domain.Item;
import domain.ItemStatus;
import domain.Rental;
import domain.RentalStatus;
import domain.User;
import repository.ItemRepository;
import repository.RentalRepository;
import repository.UserRepository;

import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.TreeMap;

/** In-memory repositories for tests that need real services without a database. */
public final class InMemory {

    public static final LocalDateTime NOW = LocalDateTime.of(2026, 1, 1, 12, 0);

    private InMemory() {}

    public static class Items implements ItemRepository {
        public final TreeMap<Long, Item> stored = new TreeMap<>();
        public final List<Long> statusUpdates = new ArrayList<>();

        public void put(Item item) {
            stored.put(item.id(), item);
        }

        @Override
        public Item insert(long ownerId, String name, String description, int costPerDay) {
            long id = stored.isEmpty() ? 1L : stored.lastKey() + 1;
            Item item = new Item(id, ownerId, name, description, costPerDay, ItemStatus.AVAILABLE, NOW);
            stored.put(id, item);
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

    public static class Users implements UserRepository {
        public final List<User> stored = new ArrayList<>();
        public final List<String> inserted = new ArrayList<>();

        @Override
        public User insert(String username) {
            inserted.add(username);
            long id = stored.stream().mapToLong(User::id).max().orElse(0L) + 1;
            User user = new User(id, username, NOW);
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

    public static class Rentals implements RentalRepository {
        public final Map<Long, Rental> stored = new HashMap<>();
        public final List<Rental> inserted = new ArrayList<>();
        public final List<Long> closedIds = new ArrayList<>();
        private final Items items;

        public Rentals(Items items) {
            this.items = items;
        }

        public void add(long id, long itemId, long renterId, LocalDateTime end, RentalStatus status) {
            stored.put(id, new Rental(id, itemId, renterId, NOW, end, null, status));
        }

        @Override
        public Rental insert(long itemId, long renterId, LocalDateTime start, LocalDateTime end) {
            long id = stored.keySet().stream().mapToLong(Long::longValue).max().orElse(0L) + 1;
            Rental rental = new Rental(id, itemId, renterId, start, end, null, RentalStatus.ACTIVE);
            inserted.add(rental);
            stored.put(id, rental);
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

