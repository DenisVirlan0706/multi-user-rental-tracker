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


    public String usernameOf(long userId) {
        return users.findById(userId).username();
    }
}
