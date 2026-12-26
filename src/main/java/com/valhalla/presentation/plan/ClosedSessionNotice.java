package com.valhalla.presentation.plan;

import com.valhalla.presentation.shared.LoginRedirects;
import com.valhalla.presentation.shared.OpenSessionMark;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.ControllerAdvice;
import org.springframework.web.bind.annotation.ModelAttribute;
import org.springframework.web.servlet.HandlerMapping;

/**
 * [PVP] AC-21: quien abre el link de un plan con la sesión ya terminada lo ve como invitado. Sin
 * avisarle, parece que su plan perdió las herramientas de edición.
 */
@ControllerAdvice(assignableTypes = PlanController.class)
public class ClosedSessionNotice {

  private static final String PUBLIC_PLAN = "/plans/{id}/public";

  @ModelAttribute("sessionClosed")
  public boolean sessionClosed(
    Authentication authentication,
    HttpServletRequest request,
    HttpServletResponse response
  ) {
    return (
      PUBLIC_PLAN.equals(request.getAttribute(HandlerMapping.BEST_MATCHING_PATTERN_ATTRIBUTE)) &&
      !LoginRedirects.isSignedIn(authentication) &&
      OpenSessionMark.take(request, response)
    );
  }
}
