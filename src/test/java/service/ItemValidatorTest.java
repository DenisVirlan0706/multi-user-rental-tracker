package service;

import exception.BusinessRuleException;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

class ItemValidatorTest {

    private ItemValidator itemValidator;

    @BeforeEach
    void setUp() {
        itemValidator = new ItemValidator();
    }

    @Test
    void validItem_doesNotThrow() {
        assertDoesNotThrow(() ->
                itemValidator.validate("Laptop Gaming", "Laptop performant pentru programare.", 4500));
    }

    @Test
    void nullName_throws() {
        BusinessRuleException ex = assertThrows(BusinessRuleException.class,
                () -> itemValidator.validate(null, "Descriere validă", 100));

        assertEquals("Item name cannot be empty.", ex.getMessage());
    }

    @Test
    void blankName_throws() {
        assertThrows(BusinessRuleException.class,
                () -> itemValidator.validate("   ", "Descriere validă", 100));
    }

    @Test
    void nameTooLong_throws() {
        BusinessRuleException ex = assertThrows(BusinessRuleException.class,
                () -> itemValidator.validate("a".repeat(101), "Descriere validă", 100));

        assertEquals("Item name is too long.", ex.getMessage());
    }

    @Test
    void nullDescription_throws() {
        BusinessRuleException ex = assertThrows(BusinessRuleException.class,
                () -> itemValidator.validate("Item Valid", null, 100));

        assertEquals("Description cannot be empty.", ex.getMessage());
    }

    @Test
    void emptyDescription_throws() {          // înainte: emptyDescription_isAllowed
        assertThrows(BusinessRuleException.class,
                () -> itemValidator.validate("Item Valid", "", 100));
    }

    @Test
    void descriptionTooLong_throws() {
        assertThrows(BusinessRuleException.class,
                () -> itemValidator.validate("Item Valid", "a".repeat(501), 100));
    }

    @Test
    void zeroCost_isAllowed() {               // înainte: zeroCost_throws
        assertDoesNotThrow(() -> itemValidator.validate("Item Valid", "Descriere validă", 0));
    }
    @Test
    void negativeCost_throws() {
        BusinessRuleException ex = assertThrows(BusinessRuleException.class,
                () -> itemValidator.validate("Item Valid", "Descriere validă", -10));

        assertEquals("Cost per day cannot be negative.", ex.getMessage());
    }

}