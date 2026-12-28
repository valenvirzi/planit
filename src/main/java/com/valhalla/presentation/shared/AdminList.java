package com.valhalla.presentation.shared;

import com.valhalla.domain.paging.ResultPage;
import com.valhalla.language.Texts;
import java.net.URLEncoder;
import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;

/**
 * Un listado del panel tal como se lo está mirando: la página de resultados y los filtros con los
 * que salió. Arma las direcciones que los conservan, para pasar de página y para que cada acción
 * vuelva al mismo lugar (ver {@link ListReturn}).
 *
 * @param path dirección del listado, sin filtros
 * @param filters filtros por nombre de parámetro; uno nulo o vacío no está aplicado
 * @param results página de resultados
 */
public record AdminList<T>(String path, Map<String, String> filters, ResultPage<T> results) {
  /** En celular cada fila es una tarjeta: más que esto es una página interminable. */
  public static final int PAGE_SIZE = 25;

  private static final String PAGE = "page";
  private static final int FIRST_PAGE = 1;

  /** Número de página de la dirección; lo que no es una página posible vale 1. */
  public static int pageNumber(String raw) {
    return raw != null && raw.matches("[1-9][0-9]{0,5}") ? Integer.parseInt(raw) : FIRST_PAGE;
  }

  /** Un filtro de dos valores: {@code null}, sin filtrar, si no es ninguno de los dos. */
  public static Boolean flag(String raw, String whenTrue, String whenFalse) {
    if (whenTrue.equals(raw)) {
      return Boolean.TRUE;
    }
    return whenFalse.equals(raw) ? Boolean.FALSE : null;
  }

  public List<T> items() {
    return results.items();
  }

  public boolean filtered() {
    return !applied().isEmpty();
  }

  /** "120 usuarios", "26–50 de 120 usuarios" o "3 usuarios · 120 en total", según el caso. */
  public String summary(String one, String many) {
    String unit = results.matches() == 1 ? one : many;
    boolean paged = results.pages() > 1;
    if (paged && filtered()) {
      return Texts.get(
        "admin.list.summary-paged-filtered",
        results.first(),
        results.last(),
        results.matches(),
        unit,
        results.total()
      );
    }
    if (paged) {
      return Texts.get(
        "admin.list.summary-paged",
        results.first(),
        results.last(),
        results.matches(),
        unit
      );
    }
    if (filtered()) {
      return Texts.get("admin.list.summary-filtered", results.matches(), unit, results.total());
    }
    return Texts.get("admin.list.summary", results.matches(), unit);
  }

  /** Filtros y página actuales como query string, o {@code null} si es la primera sin filtrar. */
  public String from() {
    String query = query(results.number());
    return query.isEmpty() ? null : query;
  }

  /** Dirección de la página anterior, o {@code null} en la primera. */
  public String previous() {
    return results.number() > FIRST_PAGE ? href(results.number() - 1) : null;
  }

  /** Dirección de la página siguiente, o {@code null} en la última. */
  public String next() {
    return results.number() < results.pages() ? href(results.number() + 1) : null;
  }

  private String href(int page) {
    String query = query(page);
    return query.isEmpty() ? path : path + "?" + query;
  }

  private String query(int page) {
    String query = applied()
      .stream()
      .map(filter -> filter.getKey() + "=" + encode(filter.getValue()))
      .collect(Collectors.joining("&"));
    if (page == FIRST_PAGE) {
      return query;
    }
    return (query.isEmpty() ? "" : query + "&") + PAGE + "=" + page;
  }

  private List<Map.Entry<String, String>> applied() {
    return filters
      .entrySet()
      .stream()
      .filter(filter -> filter.getValue() != null && !filter.getValue().isBlank())
      .toList();
  }

  private static String encode(String value) {
    return URLEncoder.encode(value, StandardCharsets.UTF_8);
  }
}
