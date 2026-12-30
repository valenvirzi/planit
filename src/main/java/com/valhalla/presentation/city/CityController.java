package com.valhalla.presentation.city;

import com.valhalla.domain.place.City;
import com.valhalla.presentation.shared.LoginRedirects;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import java.util.Map;
import java.util.regex.Pattern;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Controller;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.server.ResponseStatusException;
import org.springframework.web.servlet.ModelAndView;

/**
 * Elegir la ciudad. Las opciones son links y no un formulario por lo mismo que el cambio de idioma:
 * así funcionan sin JavaScript y sin abrir una sesión.
 */
@Controller
public class CityController {

  private static final String PATH = "/city";
  private static final String DEFAULT_DESTINATION = "/explore";
  /**
   * Lo que ataba la página de vuelta a otra ciudad: el lugar abierto en Explorar y, en los planes
   * públicos, "Todas las ciudades" y el número de página.
   */
  private static final Pattern TIED_TO_A_CITY = Pattern.compile(
    "(?<=[?&])(?:place|city|page)=[^&#]*(?:&|$)"
  );

  @GetMapping(PATH)
  public ModelAndView cities(@RequestParam(required = false) String redirect, City visitorCity) {
    return new ModelAndView(
      "pages/city",
      Map.of("current", visitorCity, "destination", destination(redirect))
    );
  }

  @GetMapping("/city/{slug}")
  public String choose(
    @PathVariable String slug,
    @RequestParam(required = false) String redirect,
    HttpServletRequest request,
    HttpServletResponse response
  ) {
    City chosen = City
      .ofSlug(slug)
      .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND));
    VisitorCity.remember(chosen, request, response);
    String untied = TIED_TO_A_CITY.matcher(destination(redirect)).replaceAll("");
    return LoginRedirects.viewOf(untied.replaceFirst("[?&]$", ""));
  }

  private static String destination(String redirect) {
    boolean usable = LoginRedirects.isSafeInternalPath(redirect) && !redirect.startsWith(PATH);
    return usable ? redirect : DEFAULT_DESTINATION;
  }
}
