package com.valhalla.presentation.shared;

import java.net.URLEncoder;
import java.nio.charset.StandardCharsets;
import java.util.regex.Pattern;
import org.springframework.web.context.request.RequestContextHolder;
import org.springframework.web.context.request.ServletRequestAttributes;

/**
 * La vuelta a un listado del panel, en la página y con los filtros con los que se salió. El listado
 * manda su query string ({@link AdminList#from}) en {@code from}; las acciones de la fila y la
 * edición lo reenvían, y la redirección lo repone.
 */
public final class ListReturn {

  public static final String PARAM = "from";

  /** Lo que escribe {@link AdminList}: pares ya codificados. Nada que pueda cambiar de página. */
  private static final Pattern QUERY = Pattern.compile("[A-Za-z0-9.*_%+=&-]{1,1000}");

  private ListReturn() {}

  /** El {@code from} que llegó si es la query de un listado; si no, {@code null}. */
  public static String valid(String from) {
    return from != null && QUERY.matcher(from).matches() ? from : null;
  }

  /** {@code list}, con los filtros y la página que trajo el pedido actual. */
  public static String to(String list) {
    String from = current();
    return from == null ? list : list + "?" + from;
  }

  /** {@code page}, una pantalla de la que después se vuelve al listado: le pasa el {@code from}. */
  public static String through(String page) {
    String from = current();
    return from == null
      ? page
      : page + "?" + PARAM + "=" + URLEncoder.encode(from, StandardCharsets.UTF_8);
  }

  private static String current() {
    return RequestContextHolder.getRequestAttributes() instanceof ServletRequestAttributes servlet
      ? valid(servlet.getRequest().getParameter(PARAM))
      : null;
  }
}
