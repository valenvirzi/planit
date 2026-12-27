package com.valhalla.presentation.shared;

import com.valhalla.language.Languages;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import java.util.Locale;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Controller;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.server.ResponseStatusException;
import org.springframework.web.servlet.LocaleResolver;

/**
 * El cambio de idioma. Es un link y no un formulario para que funcione sin sesión: un formulario
 * necesita su token, y pedirlo abriría una sesión por cada visita. {@code /language/en} también
 * sirve para compartir el sitio en un idioma.
 */
@Controller
public class LanguageController {

  private final LocaleResolver localeResolver;

  public LanguageController(LocaleResolver localeResolver) {
    this.localeResolver = localeResolver;
  }

  @GetMapping("/language/{code}")
  public String choose(
    @PathVariable("code") String code,
    @RequestParam(value = "redirect", required = false) String redirect,
    HttpServletRequest request,
    HttpServletResponse response
  ) {
    Locale chosen = Languages
      .ofCode(code)
      .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND));
    this.localeResolver.setLocale(request, response, chosen);
    return LoginRedirects.viewOf(LoginRedirects.isSafeInternalPath(redirect) ? redirect : "/");
  }
}
