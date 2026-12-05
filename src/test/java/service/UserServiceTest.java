package service;

import exception.NotFoundException;
import org.junit.jupiter.api.Test;
import support.ServiceTestBase;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

class UserServiceTest extends ServiceTestBase {

    @Test
    void usernameOfReturnsTheNameOfAnExistingUser() {
        long id = users.insert("alice").id();

        assertEquals("alice", userService.usernameOf(id));
    }

    @Test
    void usernameOfDifferentUsersReturnsDifferentNames() {
        long aliceId = users.insert("alice").id();
        long bobId = users.insert("bob").id();

        assertEquals("alice", userService.usernameOf(aliceId));
        assertEquals("bob", userService.usernameOf(bobId));
    }

    @Test
    void usernameOfMissingUserThrowsNotFound() {
        assertThrows(NotFoundException.class, () -> userService.usernameOf(999));
    }
}
