package com.valhalla.infrastructure.user;

import com.valhalla.domain.plan.PlanDiscovery;
import com.valhalla.domain.user.PasswordReset;
import com.valhalla.domain.user.PasswordResetRepository;
import com.valhalla.domain.user.User;
import com.valhalla.domain.user.UserRepository;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.security.SecureRandom;
import java.time.Clock;
import java.util.Base64;
import java.util.HexFormat;
import java.util.Optional;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * [AUT] La vida de un link de recuperación en la base: emitirlo, reconocerlo y gastarlo. Cada
 * método es una transacción; los correos y las sesiones los maneja {@link RecoverPasswordService},
 * cuando la transacción ya terminó.
 */
@Service
@Transactional
public class PasswordResetTokens {

  private static final int TOKEN_BYTES = 32;

  private final SecureRandom random = new SecureRandom();
  private final PasswordResetRepository passwordResetRepository;
  private final UserRepository userRepository;
  private final PasswordEncoder passwordEncoder;
  private final Clock clock;

  @Autowired
  public PasswordResetTokens(
    PasswordResetRepository passwordResetRepository,
    UserRepository userRepository,
    PasswordEncoder passwordEncoder,
    Clock clock
  ) {
    this.passwordResetRepository = passwordResetRepository;
    this.userRepository = userRepository;
    this.passwordEncoder = passwordEncoder;
    this.clock = clock;
  }

  /**
   * Un token nuevo para la cuenta de {@code email}, que retira al anterior. Vacío si no hay que
   * mandar nada: no hay una cuenta activa con ese correo o recién se mandó otro.
   */
  public Optional<String> issue(String email) {
    User user = userRepository
      .findByEmail(email)
      .filter(PasswordResetTokens::canRecover)
      .orElse(null);
    if (user == null) {
      return Optional.empty();
    }
    String token = newToken();
    boolean issued = passwordResetRepository.replace(
      new PasswordReset(user, sha256(token), accountHash(user), clock.instant())
    );
    return issued ? Optional.of(token) : Optional.empty();
  }

  /** El correo de la cuenta a la que corresponde el token, si todavía sirve. No lo gasta. */
  @Transactional(readOnly = true)
  public Optional<String> accountOf(String token) {
    return liveAccount(token).map(User::getEmail);
  }

  /**
   * Gasta el token y guarda la contraseña nueva, o ninguna de las dos cosas. Devuelve el correo de
   * la cuenta, o vacío si el token ya no sirve.
   */
  public Optional<String> redeem(String token, String newRawPassword) {
    User user = liveAccount(token).orElse(null);
    if (user == null || !passwordResetRepository.consume(sha256(token), clock.instant())) {
      return Optional.empty();
    }
    user.changePassword(newRawPassword, passwordEncoder);
    userRepository.update(user);
    return Optional.of(user.getEmail());
  }

  private Optional<User> liveAccount(String token) {
    if (token == null) {
      return Optional.empty();
    }
    return passwordResetRepository
      .findLive(sha256(token), clock.instant())
      .filter(reset -> accountHash(reset.getUser()).equals(reset.getAccountHash()))
      .map(PasswordReset::getUser)
      .filter(PasswordResetTokens::canRecover);
  }

  /**
   * Cualquier cuenta activa, administradores incluidos: quien recibe el correo es su dueño. La
   * excepción es la cuenta de la plataforma, que existe solo para firmar planes y no tiene acceso
   * (25-PABM, AC-18).
   */
  private static boolean canRecover(User user) {
    return (
      Boolean.TRUE.equals(user.getActive()) &&
      !PlanDiscovery.PLANIT_EMAIL.equalsIgnoreCase(user.getEmail())
    );
  }

  private static String accountHash(User user) {
    return sha256(user.getEmail() + "\n" + user.getPassword());
  }

  private String newToken() {
    byte[] bytes = new byte[TOKEN_BYTES];
    random.nextBytes(bytes);
    return Base64.getUrlEncoder().withoutPadding().encodeToString(bytes);
  }

  private static String sha256(String value) {
    try {
      byte[] digest = MessageDigest
        .getInstance("SHA-256")
        .digest(value.getBytes(StandardCharsets.UTF_8));
      return HexFormat.of().formatHex(digest);
    } catch (NoSuchAlgorithmException e) {
      throw new IllegalStateException("Toda JVM trae SHA-256", e);
    }
  }
}
