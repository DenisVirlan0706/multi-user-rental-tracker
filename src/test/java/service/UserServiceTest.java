package service;

import domain.User;
import exception.BusinessRuleException;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.NullAndEmptySource;
import org.junit.jupiter.params.provider.ValueSource;
import repository.UserRepository;

import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.*;

class UserServiceTest {

    private static final LocalDateTime NOW = LocalDateTime.of(2026, 1, 1, 12, 0);

    private FakeUserRepository users;
    private UserService service;

    @BeforeEach
    void setUp() {
        users = new FakeUserRepository();
        service = new UserService(users);
    }

    // ---------- loadOwner ----------

    @Test
    void loadOwnerReturnsEmptyWhenNoUserExists() {
        assertTrue(service.loadOwner().isEmpty());
    }

    @Test
    void loadOwnerReturnsExistingUser() {
        users.stored.add(new User(1L, "denis", NOW));

        Optional<User> owner = service.loadOwner();

        assertTrue(owner.isPresent());
        assertEquals("denis", owner.get().username());
    }

    @Test
    void loadOwnerDoesNotCreateAnything() {
        users.stored.add(new User(1L, "denis", NOW));

        service.loadOwner();

        assertTrue(users.inserted.isEmpty());
    }

    // ---------- createOwner ----------

    @Test
    void createOwnerTrimsUsernameAndInserts() {
        User created = service.createOwner("  denis  ");

        assertEquals(List.of("denis"), users.inserted);
        assertEquals("denis", created.username());
    }

    @ParameterizedTest
    @NullAndEmptySource
    @ValueSource(strings = {"   ", "\t"})
    void createOwnerRejectsBlankUsername(String username) {
        BusinessRuleException e = assertThrows(BusinessRuleException.class,
                () -> service.createOwner(username));

        assertEquals("Username cannot be empty.", e.getMessage());
        assertTrue(users.inserted.isEmpty());
    }

    // ---------- fake ----------

    /** In-memory fake: only findFirst and insert are used by UserService. */
    private static class FakeUserRepository implements UserRepository {
        final List<User> stored = new ArrayList<>();
        final List<String> inserted = new ArrayList<>();

        @Override
        public User insert(String username) {
            inserted.add(username);
            User user = new User(stored.size() + 1L, username, NOW);
            stored.add(user);
            return user;
        }

        @Override
        public Optional<User> findFirst() {
            return stored.stream().findFirst();
        }

        @Override
        public User findById(long id) {
            throw new UnsupportedOperationException();
        }

        @Override
        public Optional<User> findByUsername(String username) {
            throw new UnsupportedOperationException();
        }
    }
}
