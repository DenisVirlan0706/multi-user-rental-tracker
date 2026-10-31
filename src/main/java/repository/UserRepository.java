package repository;

import domain.User;

import java.util.Optional;

public interface UserRepository {
      User insert(String username);
      User findById(long id);
      Optional<User> findByUsername(String username);
      Optional<User> findFirst();
}
