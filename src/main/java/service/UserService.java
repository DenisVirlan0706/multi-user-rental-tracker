package service;

import domain.User;
import repository.UserRepository;
import exception.BusinessRuleException;
import infrastructure.AppLogger;
import java.util.Map;
import java.util.Optional;

public class UserService {
    private final UserRepository users;

    public UserService(UserRepository users) { this.users = users; }

    /** Second and later launches: the existing account is loaded, never re-created. */
    public Optional<User> loadOwner() { return users.findFirst(); }

    public User createOwner(String username) {
        if (username == null || username.isBlank()) {
            AppLogger.get().warn("validation.failed", Map.of("entity", "User", "field", "username", "reason", "blank"));
            throw new BusinessRuleException("Username cannot be empty.");
        }
        User user = users.insert(username.trim());
        AppLogger.get().info("user.created", Map.of("user_id", user.id()));
        return user;
    }
    public String usernameOf(long userId) {
        return users.findById(userId).username();
    }
}
