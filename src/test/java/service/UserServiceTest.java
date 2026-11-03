package service;

import domain.User;
import exception.BusinessRuleException;
import exception.UniqueViolationException;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.NullAndEmptySource;
import org.junit.jupiter.params.provider.ValueSource;
import support.ServiceTestBase;

import java.sql.SQLException;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.*;

class UserServiceTest extends ServiceTestBase {

    @Test
    void loadOwnerReturnsEmptyWhenNoUserExists() {
        assertTrue(userService.loadOwner().isEmpty());
    }

    @Test
    void loadOwnerReturnsExistingUserWithoutCreatingAnother() throws SQLException {
        users.insert("denis");

        Optional<User> owner = userService.loadOwner();

        assertEquals("denis", owner.orElseThrow().username());
        assertEquals(1, count("users"));
    }

    @Test
    void createOwnerTrimsUsernameAndStoresIt() throws SQLException {
        User created = userService.createOwner("  denis  ");

        assertEquals("denis", created.username());
        assertEquals("denis", row("SELECT username FROM users WHERE id = ?", created.id()).get("username"));
    }

    @ParameterizedTest
    @NullAndEmptySource
    @ValueSource(strings = {"   ", "\t"})
    void createOwnerRejectsBlankUsername(String username) throws SQLException {
        BusinessRuleException e = assertThrows(BusinessRuleException.class,
                () -> userService.createOwner(username));

        assertEquals("Username cannot be empty.", e.getMessage());
        assertEquals(0, count("users"));
    }

    @Test
    void createOwnerRejectsDuplicateUsername() throws SQLException {
        userService.createOwner("denis");

        assertThrows(UniqueViolationException.class, () -> userService.createOwner("denis"));

        assertEquals(1, count("users"));
    }
}