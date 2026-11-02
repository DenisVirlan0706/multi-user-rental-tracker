package service;

import domain.Item;
import domain.ItemStatus;
import exception.BusinessRuleException;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import repository.ItemRepository;

import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

class ItemStateMachineTest {

    private RecordingItemRepository repository;
    private ItemStateMachine machine;

    @BeforeEach
    void setUp() {
        repository = new RecordingItemRepository();
        machine = new ItemStateMachine(repository);
    }

    @ParameterizedTest
    @CsvSource({
            "AVAILABLE, RENTED",
            "AVAILABLE, UNLISTED",
            "RENTED,    AVAILABLE",
            "RENTED,    UNLISTED",
            "UNLISTED,  AVAILABLE"
    })
    void allowedTransitionUpdatesStatusInRepository(ItemStatus from, ItemStatus to) {
        Item item = itemWith(from);

        machine.moveTo(item, to);

        assertEquals(1, repository.updatedIds.size());
        assertEquals(7L, repository.updatedIds.get(0));
        assertEquals(to, repository.updatedStatuses.get(0));
    }

    @ParameterizedTest
    @CsvSource({
            "AVAILABLE, AVAILABLE",
            "RENTED,    RENTED",
            "UNLISTED,  RENTED",
            "UNLISTED,  UNLISTED"
    })
    void forbiddenTransitionThrowsAndDoesNotTouchRepository(ItemStatus from, ItemStatus to) {
        Item item = itemWith(from);

        assertThrows(BusinessRuleException.class, () -> machine.moveTo(item, to));

        assertTrue(repository.updatedIds.isEmpty());
    }

    @Test
    void errorMessageNamesItemAndBothStatuses() {
        Item item = itemWith(ItemStatus.UNLISTED);

        BusinessRuleException e = assertThrows(BusinessRuleException.class,
                () -> machine.moveTo(item, ItemStatus.RENTED));

        assertEquals("Item 'Ladder' cannot go from unlisted to rented.", e.getMessage());
    }

    private static Item itemWith(ItemStatus status) {
        return new Item(7L, 1L, "Ladder", "Aluminium ladder", 10, status, LocalDateTime.of(2026, 1, 1, 12, 0));
    }

    /** Fake repository: remembers updateStatus calls, other methods are not needed here. */
    private static class RecordingItemRepository implements ItemRepository {
        final List<Long> updatedIds = new ArrayList<>();
        final List<ItemStatus> updatedStatuses = new ArrayList<>();

        @Override
        public void updateStatus(long itemId, ItemStatus status) {
            updatedIds.add(itemId);
            updatedStatuses.add(status);
        }

        @Override
        public Item insert(long ownerId, String name, String description, int costPerDay) {
            throw new UnsupportedOperationException();
        }

        @Override
        public Item findById(long id) {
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
}
