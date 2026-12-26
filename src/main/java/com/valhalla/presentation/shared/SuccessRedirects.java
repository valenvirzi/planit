package com.valhalla.presentation.shared;

import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import java.util.UUID;
import org.springframework.web.context.request.RequestContextHolder;
import org.springframework.web.context.request.ServletRequestAttributes;
import org.springframework.web.servlet.ModelAndView;
import org.springframework.web.servlet.support.RequestContextUtils;

public final class SuccessRedirects {

  private SuccessRedirects() {}

  /** [CLO] La copia se llama igual que el original: el aviso dice de quien es y quien la ve. */
  public static ModelAndView planCloned(UUID copyId) {
    return confirmed(
      "redirect:/plans/" + copyId,
      "Clonaste el plan. Esta copia es tuya y es privada hasta que la publiques."
    );
  }

  /**
   * El mismo aviso para una acción que la página manda sin recargar: lo muestra {@code path} cuando
   * la página lo abre.
   */
  public static void confirmedAt(
    String path,
    String message,
    HttpServletRequest request,
    HttpServletResponse response
  ) {
    RequestContextUtils.getOutputFlashMap(request).put("successToast", message);
    RequestContextUtils.saveOutputFlashMap(path, request, response);
  }

  public static ModelAndView confirmed(String destination, String message) {
    var attributes = RequestContextHolder.getRequestAttributes();
    if (attributes instanceof ServletRequestAttributes servlet) {
      var flash = RequestContextUtils.getOutputFlashMap(servlet.getRequest());
      if (flash != null) {
        flash.put("successToast", message);
      }
    }
    return new ModelAndView(destination);
  }
}
