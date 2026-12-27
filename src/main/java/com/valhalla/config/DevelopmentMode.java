package com.valhalla.config;

import java.nio.file.Files;
import java.nio.file.Path;
import org.springframework.core.env.Environment;

/**
 * Si la app corre desde el código fuente ({@code mvn jetty:run}) y no desde el WAR empaquetado, donde
 * la carpeta de templates no existe. {@code live.reload=false} la hace comportarse como el WAR también
 * desde el código (docs/setup.md).
 */
public final class DevelopmentMode {

  private static final Path TEMPLATES = Path.of("src/main/webapp/WEB-INF/templates");

  private DevelopmentMode() {}

  public static boolean isOn(Environment environment) {
    return (
      Files.exists(TEMPLATES) && !"false".equalsIgnoreCase(environment.getProperty("live.reload"))
    );
  }
}
