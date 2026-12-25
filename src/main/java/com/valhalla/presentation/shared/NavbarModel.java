package com.valhalla.presentation.shared;

import jakarta.servlet.http.HttpServletRequest;
import java.util.Map;
import org.springframework.security.core.Authentication;

/**
 * Lo que la barra de navegación muestra de quien tiene la sesión: nombre, avatar, avisos sin leer y
 * tema. Spring agrega esos atributos a las vistas que devuelve un controller, pero no a las que
 * salen de un {@code @ExceptionHandler}; por acá los pide {@link GlobalExceptionHandler}.
 */
@FunctionalInterface
public interface NavbarModel {
  Map<String, Object> of(Authentication authentication, HttpServletRequest request);
}
