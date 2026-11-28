package service;

import domain.User;
import repository.UserRepository;
import exception.BusinessRuleException;
import java.util.Optional;

public class UserService {
    private final UserRepository users;

    public UserService(UserRepository users) { this.users = users; }

    /** Second and later launches: the existing account is loaded, never re-created. */
    public Optional<User> loadOwner() { return users.findFirst(); }

    public User createOwner(String username) {
        if (username == null || username.isBlank()) {
            throw new BusinessRuleException("Username cannot be empty.");
        }
        return users.insert(username.trim());
    }
    public String usernameOf(long userId) {
        return users.findById(userId).username();
    }
}
