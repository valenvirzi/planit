package com.valhalla.infrastructure;

import com.valhalla.config.DevelopmentMode;
import com.valhalla.domain.exception.UserAlreadyExists;
import com.valhalla.domain.user.UserService;
import java.util.logging.Logger;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.context.ApplicationListener;
import org.springframework.context.event.ContextRefreshedEvent;
import org.springframework.core.env.Environment;
import org.springframework.stereotype.Component;

/**
 * El primer admin de una base nueva. En desarrollo es la cuenta conocida del README; en un despliegue
 * sale de {@code ADMIN_EMAIL} y {@code ADMIN_PASSWORD}, y sin las dos no se crea ninguna: una
 * contraseña publicada en el repositorio no puede abrir el panel de un sitio real.
 */
@Component
public class UserSeeder implements ApplicationListener<ContextRefreshedEvent> {

  private static final Logger LOGGER = Logger.getLogger(UserSeeder.class.getName());
  private static final String DEV_EMAIL = "test@unlam.edu.ar";
  private static final String DEV_PASSWORD = "password";

  private final Environment environment;

  @Autowired(required = false)
  private UserService userService;

  private boolean seeded = false;

  @Autowired
  public UserSeeder(Environment environment) {
    this.environment = environment;
  }

  UserSeeder(Environment environment, UserService userService) {
    this(environment);
    this.userService = userService;
  }

  @Override
  public synchronized void onApplicationEvent(ContextRefreshedEvent event) {
    if (seeded || userService == null) return;
    seeded = true;
    String email = environment.getProperty("ADMIN_EMAIL", "");
    String password = environment.getProperty("ADMIN_PASSWORD", "");
    if (!email.isBlank() && !password.isBlank()) {
      createAdmin(email, password);
    } else if (DevelopmentMode.isOn(environment)) {
      createAdmin(DEV_EMAIL, DEV_PASSWORD);
    } else {
      LOGGER.warning("ADMIN_EMAIL or ADMIN_PASSWORD missing: no admin account was created");
    }
  }

  private void createAdmin(String email, String password) {
    try {
      userService.create(email, password, "ADMIN", "Admin", "PlanIt");
      LOGGER.info("Admin account created");
    } catch (UserAlreadyExists e) {
      LOGGER.info("Admin account already exists, skipping seed");
    }
  }
}
