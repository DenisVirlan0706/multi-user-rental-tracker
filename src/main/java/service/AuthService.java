package service;

import domain.User;
import exception.BusinessRuleException;
import infrastructure.PasswordHasher;
import repository.UserRepository;

public class AuthService {

    private static final String INVALID_CREDENTIALS = "Invalid username or password.";

    private final UserRepository users;
    private final PasswordHasher hasher;
    private final Session session;

    public AuthService(UserRepository users, PasswordHasher hasher, Session session) {
        this.users = users;
        this.hasher = hasher;
        this.session = session;
    }

    public User register(String username, String password) {
        if (username == null || username.isBlank()) {
            throw new BusinessRuleException("Username cannot be empty.");
        }
        if (password == null || password.isBlank()) {
            throw new BusinessRuleException("Password cannot be empty.");
        }
        String cleanName = username.trim();
        if (users.findByUsername(cleanName).isPresent()) {
            throw new BusinessRuleException("Username already taken.");
        }
        return users.insert(cleanName, hasher.hash(password));
    }

    public void login(String username, String password) {
        if (username == null || password == null) {
            throw new BusinessRuleException(INVALID_CREDENTIALS);
        }
        String cleanName = username.trim();
        User user = users.findByUsername(cleanName)
                .orElseThrow(() -> new BusinessRuleException(INVALID_CREDENTIALS));
        String storedHash = users.findPasswordHash(cleanName)
                .orElseThrow(() -> new BusinessRuleException(INVALID_CREDENTIALS));
        if (!hasher.verify(password, storedHash)) {
            throw new BusinessRuleException(INVALID_CREDENTIALS);
        }
        session.login(user);
    }

    public void logout() {
        session.logout();
    }
}