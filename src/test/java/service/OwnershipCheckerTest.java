package service;

import domain.Item;
import domain.User;
import exception.BusinessRuleException;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.time.LocalDateTime;

import static org.junit.jupiter.api.Assertions.*;

class OwnershipCheckerTest {

    private Session session;
    private OwnershipChecker checker;
    private Item item;

    @BeforeEach
    void setUp() {
        session = new Session();
        checker = new OwnershipChecker(session);
        item = new Item(1L, 1L, "Drill", "Cordless drill", 10, null, LocalDateTime.of(2026, 6, 1, 10, 0));
    }

    @Test
    void owner_isAllowed() {
        session.login(new User(1L, "denis", LocalDateTime.of(2026, 6, 1, 10, 0)));

        assertDoesNotThrow(() -> checker.requireOwner(item));
    }

    @Test
    void otherUser_isRejected() {
        session.login(new User(2L, "maria", LocalDateTime.of(2026, 6, 1, 10, 0)));

        BusinessRuleException ex = assertThrows(BusinessRuleException.class,
                () -> checker.requireOwner(item));

        assertEquals("You can only modify your own items.", ex.getMessage());
    }

    @Test
    void nobodyLoggedIn_isRejected() {
        BusinessRuleException ex = assertThrows(BusinessRuleException.class,
                () -> checker.requireOwner(item));

        assertEquals("You must be logged in.", ex.getMessage());
    }
}