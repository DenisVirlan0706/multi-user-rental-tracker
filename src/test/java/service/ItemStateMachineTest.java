package service;

import domain.ItemStatus;
import exception.BusinessRuleException;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import support.ServiceTestBase;

import java.sql.SQLException;

import static org.junit.jupiter.api.Assertions.*;

class ItemStateMachineTest extends ServiceTestBase {

    @ParameterizedTest
    @CsvSource({
            "AVAILABLE, RENTED",
            "AVAILABLE, UNLISTED",
            "RENTED,    AVAILABLE",
            "RENTED,    UNLISTED",
            "UNLISTED,  AVAILABLE"
    })
    void allowedTransitionIsWrittenToTheDatabase(ItemStatus from, ItemStatus to) throws SQLException {
        long id = itemIn(from);

        new ItemStateMachine(items).moveTo(items.findById(id), to);

        assertEquals(to.dbValue(), itemStatus(id));
    }

    @ParameterizedTest
    @CsvSource({
            "AVAILABLE, AVAILABLE",
            "RENTED,    RENTED",
            "UNLISTED,  RENTED",
            "UNLISTED,  UNLISTED"
    })
    void forbiddenTransitionThrowsAndLeavesTheDatabaseUntouched(ItemStatus from, ItemStatus to) throws SQLException {
        long id = itemIn(from);

        assertThrows(BusinessRuleException.class,
                () -> new ItemStateMachine(items).moveTo(items.findById(id), to));

        assertEquals(from.dbValue(), itemStatus(id));
    }

    @Test
    void errorMessageNamesItemAndBothStatuses() {
        long id = itemIn(ItemStatus.UNLISTED);

        BusinessRuleException e = assertThrows(BusinessRuleException.class,
                () -> new ItemStateMachine(items).moveTo(items.findById(id), ItemStatus.RENTED));

        assertEquals("Item 'Ladder' cannot go from unlisted to rented.", e.getMessage());
    }

    private long itemIn(ItemStatus status) {
        long owner = users.insert("owner").id();
        long id = items.insert(owner, "Ladder", "Aluminium", 10).id();
        items.updateStatus(id, status);
        return id;
    }
}
