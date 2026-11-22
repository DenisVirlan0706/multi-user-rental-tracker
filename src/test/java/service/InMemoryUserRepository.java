package service;

import domain.User;
import repository.UserRepository;

import java.time.LocalDateTime;
import java.util.HashMap;
import java.util.Map;
import java.util.Optional;

class InMemoryUserRepository implements UserRepository {

    private final Map<String, User> users = new HashMap<>();
    private final Map<String, String> hashes = new HashMap<>();
    private long nextId = 1;

    @Override
    public User insert(String username) {
        return insert(username, null);
    }

    @Override
    public User insert(String username, String passwordHash) {
        User user = new User(nextId++, username, LocalDateTime.now());
        users.put(username, user);
        hashes.put(username, passwordHash);
        return user;
    }

    @Override
    public User findById(long id) {
        return users.values().stream()
                .filter(u -> u.id() == id)
                .findFirst()
                .orElseThrow();
    }

    @Override
    public Optional<User> findByUsername(String username) {
        return Optional.ofNullable(users.get(username));
    }

    @Override
    public Optional<User> findFirst() {
        return users.values().stream().findFirst();
    }

    @Override
    public Optional<String> findPasswordHash(String username) {
        return Optional.ofNullable(hashes.get(username));
    }
}