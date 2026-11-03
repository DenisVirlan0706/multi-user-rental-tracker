package domain;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

class RentalStatusTest {

    @Test
    void dbValueIsLowercase() {
        assertEquals("active", RentalStatus.ACTIVE.dbValue());
        assertEquals("closed", RentalStatus.CLOSED.dbValue());
    }

    @Test
    void fromDbIsCaseInsensitiveAndRoundTrips() {
        assertEquals(RentalStatus.ACTIVE, RentalStatus.fromDb("active"));
        assertEquals(RentalStatus.CLOSED, RentalStatus.fromDb("CLOSED"));
        for (RentalStatus status : RentalStatus.values()) {
            assertEquals(status, RentalStatus.fromDb(status.dbValue()));
        }
    }

    @Test
    void fromDbRejectsUnknownValue() {
        assertThrows(IllegalArgumentException.class, () -> RentalStatus.fromDb("pending"));
    }
}