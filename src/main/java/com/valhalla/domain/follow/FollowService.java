package com.valhalla.domain.follow;

import com.valhalla.domain.user.User;
import java.util.List;
import java.util.UUID;

/**
 * Seguir y dejar de seguir usuarios, y las lecturas que alimentan el perfil y el feed.
 *
 * <p>Seguir es idempotente y no permite seguirse a uno mismo; dejar de seguir a quien no se sigue
 * es un no-op. Ninguna de las dos operaciones rompe la vista. Una cuenta desactivada
 * no se puede seguir: responde como una que no existe.
 */
public interface FollowService {
  void follow(UUID followerId, UUID followedId);

  void unfollow(UUID followerId, UUID followedId);

  boolean isFollowing(UUID followerId, UUID followedId);

  /** Seguidores con la cuenta activa: el perfil de una desactivada no abre. */
  List<User> followers(UUID userId);

  /** Seguidos con la cuenta activa: los que ven las demas personas en el perfil. */
  List<User> activeFollowing(UUID userId);

  /** Todos los seguidos, tambien los de cuenta desactivada: la lista propia, para dejar de seguirlos. */
  List<User> following(UUID userId);

  /** Autores seguidos, para el scope Siguiendo del feed: una sola consulta. */
  List<UUID> followedIds(UUID followerId);
}
