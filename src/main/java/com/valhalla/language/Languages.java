package com.valhalla.language;

import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import org.springframework.context.i18n.LocaleContextHolder;

/** Los dos idiomas de PlanIt, y cuál va en el pedido que se está atendiendo. */
public final class Languages {

  /** Con país: los números y las fechas se escriben como en la Argentina. */
  public static final Locale SPANISH = Locale.of("es", "AR");

  public static final Locale ENGLISH = Locale.ENGLISH;

  private static final Map<String, Locale> BY_CODE = Map.of("es", SPANISH, "en", ENGLISH);

  /**
   * El idioma cuando nadie dice cuál: un bot que arma una vista previa, una tarea en segundo plano.
   * En el sitio público se elige con {@code DEFAULT_LANGUAGE=en}.
   */
  static final Locale FALLBACK = ofCode(System.getenv("DEFAULT_LANGUAGE")).orElse(SPANISH);

  private Languages() {}

  /** El idioma que se llama así ("es", "en"); vacío si no es uno de los nuestros. */
  public static Optional<Locale> ofCode(String code) {
    return code == null ? Optional.empty() : Optional.ofNullable(BY_CODE.get(code));
  }

  /** El del pedido en curso, que deja puesto {@link LanguageFilter}. */
  public static Locale current() {
    if (LocaleContextHolder.getLocaleContext() == null) {
      return FALLBACK;
    }
    return ofCode(LocaleContextHolder.getLocale().getLanguage()).orElse(ENGLISH);
  }
}
