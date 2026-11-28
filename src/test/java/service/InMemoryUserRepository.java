package service;


import domain.User;
import exception.NotFoundException;
import infrastructure.PasswordHasher;
import org.junit.jupiter.api.Test;
import repository.UserRepository;

import java.time.LocalDateTime;
import java.util.LinkedHashMap;
import java.util.HashMap;
import java.util.Map;
import java.util.Optional;


import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** In-memory UserRepository for tests that do not need a database. */
public class InMemoryUserRepository implements UserRepository {
    private final Map<Long, User> usersById = new LinkedHashMap<>();
    private final Map<String, String> hashesByUsername = new HashMap<>();
    private long nextId = 1;

    @Override
    public User insert(String username) {
        User user = new User(nextId++, username, LocalDateTime.now());
        usersById.put(user.id(), user);
        return user;
    }

    @Override
    public User insert(String username, String passwordHash) {
        User user = insert(username);
        hashesByUsername.put(username, passwordHash);
        return user;
    }

    @Override
    public User findById(long id) {
        User user = usersById.get(id);
        if (user == null) throw new NotFoundException("User " + id + " not found");
        return user;
    }

    @Override
    public Optional<User> findByUsername(String username) {
        return usersById.values().stream()
                .filter(u -> u.username().equals(username))
                .findFirst();
    }

    @Override
    public Optional<User> findFirst() {
        return usersById.values().stream().findFirst();
    }

    @Override
    public Optional<String> findPasswordHash(String username) {
        return Optional.ofNullable(hashesByUsername.get(username));
    }

}