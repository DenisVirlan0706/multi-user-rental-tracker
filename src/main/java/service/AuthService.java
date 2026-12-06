package service;

import domain.User;
import exception.BusinessRuleException;
import infrastructure.AppLogger;
import infrastructure.PasswordHasher;
import repository.UserRepository;

import java.util.Map;

public class AuthService {

    private static final String INVALID_CREDENTIALS = "Invalid username or password.";

    private final UserRepository users;
    private final PasswordHasher hasher;
    private final Session session;
    private final UserValidator validator = new UserValidator();

    public AuthService(UserRepository users, PasswordHasher hasher, Session session) {
        this.users = users;
        this.hasher = hasher;
        this.session = session;
    }

    public User register(String username, String password) {
        validator.validate(username, password);
        String cleanName = username.trim();
        if (users.findByUsername(cleanName).isPresent()) {
            throw new BusinessRuleException("Username already taken.");
        }
        User user = users.insert(cleanName, hasher.hash(password));
        AppLogger.get().info("auth.registered", Map.of("user_id", user.id()));
        return user;
    }

    public void login(String username, String password) {
        if (username == null || password == null) {
            throw rejected();
        }
        String cleanName = username.trim();
        User user = users.findByUsername(cleanName).orElseThrow(this::rejected);
        String storedHash = users.findPasswordHash(cleanName).orElseThrow(this::rejected);
        if (!hasher.verify(password, storedHash)) {
            throw rejected();
        }
        session.login(user);
        AppLogger.get().info("auth.login", Map.of("user_id", user.id()));
    }

    public void logout() {
        session.logout();
    }

    /** Same message and log entry for every failure, so nothing reveals which usernames exist. */
    private BusinessRuleException rejected() {
        AppLogger.get().warn("auth.rejected", Map.of("reason", "invalid_credentials"));
        return new BusinessRuleException(INVALID_CREDENTIALS);
    }
}
