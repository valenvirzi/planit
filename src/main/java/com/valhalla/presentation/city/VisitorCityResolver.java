package com.valhalla.presentation.city;

import com.valhalla.domain.place.City;
import jakarta.servlet.http.HttpServletRequest;
import org.springframework.core.MethodParameter;
import org.springframework.web.bind.support.WebDataBinderFactory;
import org.springframework.web.context.request.NativeWebRequest;
import org.springframework.web.method.support.HandlerMethodArgumentResolver;
import org.springframework.web.method.support.ModelAndViewContainer;

/**
 * Un parámetro {@link City} sin anotación en un controller es la ciudad de quien visita. Una ciudad
 * que viene en el pedido se pide con {@code @RequestParam}.
 */
public class VisitorCityResolver implements HandlerMethodArgumentResolver {

  @Override
  public boolean supportsParameter(MethodParameter parameter) {
    return parameter.getParameterType() == City.class;
  }

  @Override
  public City resolveArgument(
    MethodParameter parameter,
    ModelAndViewContainer container,
    NativeWebRequest request,
    WebDataBinderFactory binders
  ) {
    return VisitorCity.of(request.getNativeRequest(HttpServletRequest.class));
  }
}
