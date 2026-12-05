package service;

import exception.BusinessRuleException;
import infrastructure.PasswordHasher;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import repository.UserRepository;

import java.util.Optional;

import static org.junit.jupiter.api.Assertions.*;

class AuthServiceTest {

    private UserRepository userRepository;
    private Session session;
    private AuthService authService;

    @BeforeEach
    void setUp() {
        userRepository = new InMemoryUserRepository();
        session = new Session();
        authService = new AuthService(userRepository, new PasswordHasher(), session);
    }

    @Test
    void register_storesHashedPassword() {
        // given
        String username = "denis";
        String rawPassword = "secretPassword123";

        // when
        authService.register(username, rawPassword);

        // then
        Optional<String> storedHash = userRepository.findPasswordHash(username);
        assertTrue(storedHash.isPresent());
        assertNotEquals(rawPassword, storedHash.get());
    }

    @Test
    void register_duplicateUsername_throws() {
        // given
        authService.register("denis", "password123");

        // when / then
        assertThrows(BusinessRuleException.class, () ->
                authService.register("denis", "otherPassword456")
        );
    }

    @Test
    void register_blankUsername_throws() {
        // given
        String blankUsername = "   ";
        String password = "password123";

        // when / then
        assertThrows(BusinessRuleException.class, () ->
                authService.register(blankUsername, password)
        );
    }

    @Test
    void register_blankPassword_throws() {
        // given
        String username = "denis";
        String blankPassword = "   ";

        // when / then
        assertThrows(BusinessRuleException.class, () ->
                authService.register(username, blankPassword)
        );
    }

    @Test
    void login_correctCredentials_setsSession() {
        // given
        String username = "denis";
        String password = "password123";
        authService.register(username, password);

        // when
        authService.login(username, password);

        // then
        assertTrue(session.isLoggedIn());
        assertEquals(username, session.getCurrentUser().username());
    }

    @Test
    void login_wrongPassword_throws_andSessionStaysEmpty() {
        // given
        authService.register("denis", "password123");

        // when / then
        assertThrows(BusinessRuleException.class, () ->
                authService.login("denis", "wrongPassword")
        );
        assertFalse(session.isLoggedIn());
    }

    @Test
    void login_unknownUser_throws() {
        // given
        String unknownUser = "necunoscut";

        // when / then
        assertThrows( BusinessRuleException.class, () ->
                authService.login(unknownUser, "password123")
        );
    }

    @Test
    void logout_clearsSession() {
        // given
        authService.register("denis", "password123");
        authService.login("denis", "password123");
        assertTrue(session.isLoggedIn());

        // when
        authService.logout();

        // then
        assertFalse(session.isLoggedIn());
    }
    @Test
    void registerRejectsShortPassword() {
        BusinessRuleException e = assertThrows(BusinessRuleException.class,
                () -> authService.register("alice", "short"));
        assertEquals("Password must be at least 8 characters.", e.getMessage());
    }

    @Test
    void registerRejectsInvalidUsernameCharacters() {
        assertThrows(BusinessRuleException.class, () -> authService.register("bad name", "secret123"));
    }

    @Test
    void loginWithNullUsernameOrPasswordIsRejectedAsInvalidCredentials() {
        authService.register("alice", "secret123");

        BusinessRuleException noName = assertThrows(BusinessRuleException.class,
                () -> authService.login(null, "secret123"));
        BusinessRuleException noPassword = assertThrows(BusinessRuleException.class,
                () -> authService.login("alice", null));

        assertEquals("Invalid username or password.", noName.getMessage());
        assertEquals("Invalid username or password.", noPassword.getMessage());
        assertFalse(session.isLoggedIn());
    }

    @Test
    void accountWithoutPasswordCannotLogIn() {
        userRepository.insert("legacy"); // old account created before passwords existed: no hash stored

        BusinessRuleException e = assertThrows(BusinessRuleException.class,
                () -> authService.login("legacy", "anything123"));

        assertEquals("Invalid username or password.", e.getMessage());
        assertFalse(session.isLoggedIn());
    }
}
