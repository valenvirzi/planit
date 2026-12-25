package com.valhalla.infrastructure.user;

import com.valhalla.domain.user.PasswordReset;
import com.valhalla.domain.user.PasswordResetRepository;
import java.time.Instant;
import java.util.Optional;
import java.util.UUID;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Repository;

@Repository
public class PasswordResetRepositoryImpl implements PasswordResetRepository {

  private final JpaPasswordResetRepository jpaPasswordResetRepository;

  @Autowired
  public PasswordResetRepositoryImpl(JpaPasswordResetRepository jpaPasswordResetRepository) {
    this.jpaPasswordResetRepository = jpaPasswordResetRepository;
  }

  @Override
  public Optional<PasswordReset> findLive(String tokenHash, Instant now) {
    return jpaPasswordResetRepository.findLive(tokenHash, now);
  }

  @Override
  public boolean replace(PasswordReset reset) {
    UUID userId = reset.getUser().getId();
    int renewed = jpaPasswordResetRepository.renew(
      userId,
      reset.getTokenHash(),
      reset.getAccountHash(),
      reset.getRequestedAt(),
      reset.getExpiresAt(),
      reset.getRequestedAt().minus(PasswordReset.COOLDOWN)
    );
    if (renewed > 0) {
      return true;
    }
    if (jpaPasswordResetRepository.existsById(userId)) {
      return false;
    }
    // Dos primeros pedidos a la vez: la clave deja entrar a uno, y el otro no manda correo.
    jpaPasswordResetRepository.saveAndFlush(reset);
    return true;
  }

  @Override
  public boolean consume(String tokenHash, Instant now) {
    return jpaPasswordResetRepository.consume(tokenHash, now) == 1;
  }
}
