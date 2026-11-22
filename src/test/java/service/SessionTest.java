package service;

import domain.User;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.time.LocalDateTime;

import static org.junit.jupiter.api.Assertions.*;

class SessionTest {

    private Session session;
    private User user;

    @BeforeEach
    void setUp() {
        session = new Session();
        user = new User(1L, "denis", LocalDateTime.now());
    }

    @Test
    void newSession_hasNoLoggedInUser() {
        assertFalse(session.isLoggedIn());
    }

    @Test
    void login_setsCurrentUser() {
        session.login(user);

        assertTrue(session.isLoggedIn());
        assertEquals(user, session.getCurrentUser());
    }

    @Test
    void logout_clearsCurrentUser() {
        session.login(user);
        session.logout();

        assertFalse(session.isLoggedIn());
    }

    @Test
    void getCurrentUser_whenNobodyLoggedIn_throws() {
        assertThrows(IllegalStateException.class, () -> session.getCurrentUser());
    }

    @Test
    void login_withNull_throws() {
        assertThrows(IllegalArgumentException.class, () -> session.login(null));
    }
}
