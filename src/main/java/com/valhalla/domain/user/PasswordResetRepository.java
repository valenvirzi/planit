package com.valhalla.domain.user;

import java.time.Instant;
import java.util.Optional;

public interface PasswordResetRepository {
  /** El link con ese hash, si todavía no venció en {@code now}. */
  Optional<PasswordReset> findLive(String tokenHash, Instant now);

  /**
   * Guarda el link y retira el anterior de la cuenta. No escribe nada, y devuelve {@code false}, si
   * el anterior se pidió hace menos de {@link PasswordReset#COOLDOWN}.
   */
  boolean replace(PasswordReset reset);

  /**
   * Gasta el link. Es una sola escritura, así que de dos usos simultáneos solo uno recibe
   * {@code true}.
   */
  boolean consume(String tokenHash, Instant now);
}
