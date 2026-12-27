package com.valhalla.language;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.util.Arrays;
import org.springframework.context.MessageSource;
import org.springframework.context.support.ResourceBundleMessageSource;
import org.springframework.core.io.support.PathMatchingResourcePatternResolver;

/**
 * Los textos que ve una persona, por clave y en el idioma del pedido. Salen de los archivos
 * {@code i18n/<tema>_es.properties} y {@code i18n/<tema>_en.properties}: los mismos que lee
 * {@code #{clave}} en un template y {@code "{clave}"} en la anotación de un formulario.
 *
 * <p>Estático para que una excepción o una regla puedan escribir su mensaje sin recibir un bean.
 */
public final class Texts {

  private static final String SPANISH_FILE = "_es.properties";
  private static final ResourceBundleMessageSource SOURCE = load();

  private Texts() {}

  /** @param args los valores de {@code {0}}, {@code {1}}...; sin ellos el texto sale tal cual */
  public static String get(String key, Object... args) {
    return SOURCE.getMessage(key, args, Languages.current());
  }

  /** Los mismos textos, para Spring y Thymeleaf. */
  public static MessageSource messageSource() {
    return SOURCE;
  }

  private static ResourceBundleMessageSource load() {
    ResourceBundleMessageSource source = new ResourceBundleMessageSource();
    source.setBasenames(topics());
    source.setDefaultEncoding("UTF-8");
    source.setFallbackToSystemLocale(false);
    return source;
  }

  /** Cada archivo que se agrega a {@code i18n/} se toma solo. */
  private static String[] topics() {
    try {
      return Arrays
        .stream(
          new PathMatchingResourcePatternResolver().getResources("classpath*:i18n/*" + SPANISH_FILE)
        )
        .map(file -> "i18n/" + file.getFilename().replace(SPANISH_FILE, ""))
        .distinct()
        .sorted()
        .toArray(String[]::new);
    } catch (IOException e) {
      throw new UncheckedIOException(e);
    }
  }
}
