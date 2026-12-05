package service;


import repository.UserRepository;
import exception.BusinessRuleException;
import infrastructure.AppLogger;
import java.util.Map;


public class UserService {
    private final UserRepository users;

    public UserService(UserRepository users) { this.users = users; }

    /** Second and later launches: the existing account is loaded, never re-created. */



    public String usernameOf(long userId) {
        return users.findById(userId).username();
    }
}
