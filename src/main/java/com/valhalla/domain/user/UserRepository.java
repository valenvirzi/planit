package com.valhalla.domain.user;

import com.valhalla.domain.exception.UserNotFoundException;
import com.valhalla.domain.paging.ResultPage;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface UserRepository {
  List<User> findAll();
  /** [USEARCH] Query accent-insensitive del nombre/apellido, sin el propio usuario ni inactivos. */
  List<User> searchByName(String normalizedQuery, UUID excludeUserId);
  /**
   * Una página de usuarios por nombre, apellido o correo, ordenados por nombre. El texto llega
   * normalizado y escapado; {@code role} y {@code active} nulos no filtran.
   */
  ResultPage<User> search(String normalizedText, String role, Boolean active, int page, int size);
  Optional<User> findById(UUID id);
  Optional<User> findByEmail(String email);
  boolean existsByEmail(String email);
  boolean existsById(UUID id);
  void save(User user);
  void deleteById(UUID id);

  default void update(User user) {
    if (user.getId() == null) {
      throw new UserNotFoundException();
    }
    if (!existsById(user.getId())) {
      throw new UserNotFoundException();
    }
    save(user);
  }
}
