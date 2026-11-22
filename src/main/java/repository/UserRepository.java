package repository;

import domain.User;

import java.util.Optional;

public interface UserRepository {
      User insert(String username);
      User insert(String username, String passwordHash);
      Optional<String> findPasswordHash(String username);
      User findById(long id);
      Optional<User> findByUsername(String username);
      Optional<User> findFirst();
}
