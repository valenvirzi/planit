package com.valhalla.presentation.shared;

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
