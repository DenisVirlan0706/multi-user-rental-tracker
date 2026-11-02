package domain;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

class ItemStatusTest {

    @Test
    void availableCanBeRentedOrUnlistedButNotAvailableAgain() {
        assertTrue(ItemStatus.AVAILABLE.canMoveTo(ItemStatus.RENTED));
        assertTrue(ItemStatus.AVAILABLE.canMoveTo(ItemStatus.UNLISTED));
        assertFalse(ItemStatus.AVAILABLE.canMoveTo(ItemStatus.AVAILABLE));
    }

    @Test
    void rentedCanBeReturnedOrUnlistedButNotRentedAgain() {
        assertTrue(ItemStatus.RENTED.canMoveTo(ItemStatus.AVAILABLE));
        assertTrue(ItemStatus.RENTED.canMoveTo(ItemStatus.UNLISTED));
        assertFalse(ItemStatus.RENTED.canMoveTo(ItemStatus.RENTED));
    }

    @Test
    void unlistedCanOnlyBecomeAvailable() {
        assertTrue(ItemStatus.UNLISTED.canMoveTo(ItemStatus.AVAILABLE));
        assertFalse(ItemStatus.UNLISTED.canMoveTo(ItemStatus.RENTED));
        assertFalse(ItemStatus.UNLISTED.canMoveTo(ItemStatus.UNLISTED));
    }

    @Test
    void dbValueIsLowercase() {
        assertEquals("available", ItemStatus.AVAILABLE.dbValue());
        assertEquals("rented", ItemStatus.RENTED.dbValue());
        assertEquals("unlisted", ItemStatus.UNLISTED.dbValue());
    }

    @Test
    void fromDbIsCaseInsensitiveAndRoundTrips() {
        assertEquals(ItemStatus.RENTED, ItemStatus.fromDb("rented"));
        assertEquals(ItemStatus.RENTED, ItemStatus.fromDb("RENTED"));
        for (ItemStatus status : ItemStatus.values()) {
            assertEquals(status, ItemStatus.fromDb(status.dbValue()));
        }
    }

    @Test
    void fromDbRejectsUnknownValue() {
        assertThrows(IllegalArgumentException.class, () -> ItemStatus.fromDb("broken"));
    }
}
