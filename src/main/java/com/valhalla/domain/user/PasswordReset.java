package com.valhalla.domain.user;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.FetchType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.MapsId;
import jakarta.persistence.OneToOne;
import jakarta.persistence.Table;
import java.time.Duration;
import java.time.Instant;
import java.util.UUID;
import org.hibernate.annotations.OnDelete;
import org.hibernate.annotations.OnDeleteAction;

/**
 * [AUT] El link vigente para elegir una contraseña nueva. La clave es el usuario: hay uno solo por
 * cuenta, así que pedir otro reemplaza al anterior y usarlo borra la fila.
 *
 * <p>Guarda hashes: el token en claro solo existe en el correo. {@code accountHash} es la huella del
 * correo y la contraseña que tenía la cuenta al pedirlo. Si cambian por otro camino (el perfil, el
 * panel de admin), el link ya no corresponde a esa cuenta y deja de servir.
 *
 * <p>La FK borra en cascada: eliminar un usuario no depende de si tenía un link pendiente.
 */
@Entity
@Table(name = "password_resets")
public class PasswordReset {

  /** Cuánto dura un link. El correo y las pantallas lo dicen leyendo este valor. */
  public static final Duration VALIDITY = Duration.ofMinutes(30);

  /** Cada cuánto, como mucho, sale un correo para la misma cuenta. */
  public static final Duration COOLDOWN = Duration.ofMinutes(1);

  @Id
  @Column(name = "user_id")
  private UUID userId;

  @MapsId
  @OneToOne(fetch = FetchType.LAZY, optional = false)
  @JoinColumn(name = "user_id")
  @OnDelete(action = OnDeleteAction.CASCADE)
  private User user;

  @Column(name = "token_hash", nullable = false, unique = true, length = 64)
  private String tokenHash;

  @Column(name = "account_hash", nullable = false, length = 64)
  private String accountHash;

  @Column(name = "requested_at", nullable = false)
  private Instant requestedAt;

  @Column(name = "expires_at", nullable = false)
  private Instant expiresAt;

  protected PasswordReset() {}

  public PasswordReset(User user, String tokenHash, String accountHash, Instant requestedAt) {
    this.user = user;
    this.tokenHash = tokenHash;
    this.accountHash = accountHash;
    this.requestedAt = requestedAt;
    this.expiresAt = requestedAt.plus(VALIDITY);
  }

  public User getUser() {
    return user;
  }

  public String getTokenHash() {
    return tokenHash;
  }

  public String getAccountHash() {
    return accountHash;
  }

  public Instant getRequestedAt() {
    return requestedAt;
  }

  public Instant getExpiresAt() {
    return expiresAt;
  }
}
