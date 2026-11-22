package service;

import exception.BusinessRuleException;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.time.LocalDateTime;

import static org.junit.jupiter.api.Assertions.*;

class RentalValidatorTest {

    private RentalValidator rentalValidator;

    @BeforeEach
    void setUp() {
        rentalValidator = new RentalValidator();
    }

    @Test
    void validDates_doesNotThrow() {
        LocalDateTime start = LocalDateTime.of(2026, 6, 1, 10, 0);
        LocalDateTime end = LocalDateTime.of(2026, 6, 10, 10, 0);

        assertDoesNotThrow(() -> rentalValidator.validate(start, end));
    }

    @Test
    void nullStart_throws() {
        LocalDateTime end = LocalDateTime.of(2026, 6, 10, 10, 0);

        BusinessRuleException ex = assertThrows(BusinessRuleException.class,
                () -> rentalValidator.validate(null, end));

        assertEquals("Rental dates are required.", ex.getMessage());
    }

    @Test
    void nullEnd_throws() {
        LocalDateTime start = LocalDateTime.of(2026, 6, 1, 10, 0);

        assertThrows(BusinessRuleException.class,
                () -> rentalValidator.validate(start, null));
    }

    @Test
    void endBeforeStart_throws() {
        LocalDateTime start = LocalDateTime.of(2026, 6, 10, 10, 0);
        LocalDateTime end = LocalDateTime.of(2026, 6, 5, 10, 0);

        BusinessRuleException ex = assertThrows(BusinessRuleException.class,
                () -> rentalValidator.validate(start, end));

        assertEquals("End must be after start.", ex.getMessage());
    }

    @Test
    void endEqualsStart_throws() {
        LocalDateTime same = LocalDateTime.of(2026, 6, 5, 10, 0);

        assertThrows(BusinessRuleException.class,
                () -> rentalValidator.validate(same, same));
    }
}
