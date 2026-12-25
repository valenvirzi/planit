package com.valhalla.infrastructure.user;

import com.valhalla.domain.user.PasswordReset;
import java.time.Instant;
import java.util.Optional;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface JpaPasswordResetRepository extends JpaRepository<PasswordReset, UUID> {
  @Query(
    "select r from PasswordReset r join fetch r.user " +
    "where r.tokenHash = :tokenHash and r.expiresAt > :now"
  )
  Optional<PasswordReset> findLive(@Param("tokenHash") String tokenHash, @Param("now") Instant now);

  @Modifying
  @Query(
    "update PasswordReset r set r.tokenHash = :tokenHash, r.accountHash = :accountHash, " +
    "r.requestedAt = :requestedAt, r.expiresAt = :expiresAt " +
    "where r.userId = :userId and r.requestedAt <= :notAfter"
  )
  int renew(
    @Param("userId") UUID userId,
    @Param("tokenHash") String tokenHash,
    @Param("accountHash") String accountHash,
    @Param("requestedAt") Instant requestedAt,
    @Param("expiresAt") Instant expiresAt,
    @Param("notAfter") Instant notAfter
  );

  @Modifying
  @Query("delete from PasswordReset r where r.tokenHash = :tokenHash and r.expiresAt > :now")
  int consume(@Param("tokenHash") String tokenHash, @Param("now") Instant now);
}
