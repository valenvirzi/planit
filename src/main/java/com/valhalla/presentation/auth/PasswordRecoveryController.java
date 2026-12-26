package com.valhalla.presentation.auth;

import com.valhalla.domain.user.PasswordReset;
import com.valhalla.infrastructure.user.RecoverPasswordService;
import com.valhalla.presentation.shared.LoginRedirects;
import com.valhalla.presentation.shared.OpenSessionMark;
import com.valhalla.presentation.shared.RecoverPasswordRequest;
import com.valhalla.presentation.shared.ResetPasswordRequest;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import jakarta.servlet.http.HttpSession;
import jakarta.validation.Valid;
import java.nio.charset.StandardCharsets;
import java.util.Optional;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.HttpHeaders;
import org.springframework.security.core.Authentication;
import org.springframework.security.web.authentication.logout.SecurityContextLogoutHandler;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.validation.BindingResult;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.ModelAttribute;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;

/**
 * [AUT] Recuperación de contraseña: pedir el link, abrirlo y elegir la contraseña nueva.
 *
 * <p>El token pasa a la sesión apenas se abre el link y la dirección queda limpia, así que no
 * termina en el historial, en un form ni en el Referer. Abrir el link no lo gasta: hay programas de
 * correo que siguen los links antes que la persona.
 */
@Controller
@RequestMapping("/auth")
public class PasswordRecoveryController {

  private static final String FORGOT_VIEW = "pages/auth/user/forgot-password";
  private static final String SENT_VIEW = "pages/auth/user/recovery-sent";
  private static final String RESET_VIEW = "pages/auth/user/reset-password";
  private static final String EXPIRED_VIEW = "pages/auth/user/reset-link-expired";
  private static final String TOKEN_ATTRIBUTE = "passwordResetToken";

  /** El tope de BCrypt. */
  private static final int MAX_PASSWORD_BYTES = 72;

  private final RecoverPasswordService recoverPasswordService;

  @Autowired
  public PasswordRecoveryController(RecoverPasswordService recoverPasswordService) {
    this.recoverPasswordService = recoverPasswordService;
  }

  /** Cuánto dura el link: las pantallas lo dicen con el valor que se aplica. */
  @ModelAttribute("linkMinutes")
  public long linkMinutes() {
    return PasswordReset.VALIDITY.toMinutes();
  }

  // --- PEDIR EL LINK ---

  @GetMapping("/forgot-password")
  public String showForgotPasswordForm(
    @RequestParam(value = "redirect", required = false) String redirect,
    Model model
  ) {
    model.addAttribute("recoverPasswordRequest", new RecoverPasswordRequest());
    addDestination(model, redirect);
    return FORGOT_VIEW;
  }

  /** Con un correo bien escrito la respuesta es siempre la misma pantalla (AC-08). */
  @PostMapping("/recover")
  public String handleForgotPassword(
    @Valid @ModelAttribute("recoverPasswordRequest") RecoverPasswordRequest form,
    BindingResult bindingResult,
    @RequestParam(value = "redirect", required = false) String redirect,
    Model model
  ) {
    addDestination(model, redirect);
    if (bindingResult.hasErrors()) {
      return FORGOT_VIEW;
    }
    recoverPasswordService.requestLink(form.getEmail());
    return SENT_VIEW;
  }

  /** La vuelta que traía el login sigue en el form y en los links de regreso (AC-15). */
  private static void addDestination(Model model, String redirect) {
    if (LoginRedirects.isSafeInternalPath(redirect)) {
      model.addAttribute("destination", redirect);
    }
  }

  // --- ELEGIR LA CONTRASEÑA ---

  @GetMapping("/reset-password")
  public String showResetForm(
    @RequestParam(value = "token", required = false) String token,
    Model model,
    HttpSession session,
    HttpServletResponse response
  ) {
    keepPrivate(response);
    if (token != null) {
      session.setAttribute(TOKEN_ATTRIBUTE, token);
      return "redirect:/auth/reset-password";
    }
    model.addAttribute("resetPasswordRequest", new ResetPasswordRequest());
    return resetView(model, session, response);
  }

  @PostMapping("/reset-password")
  public String handleReset(
    @Valid @ModelAttribute("resetPasswordRequest") ResetPasswordRequest form,
    BindingResult bindingResult,
    Model model,
    Authentication authentication,
    HttpServletRequest request,
    HttpServletResponse response
  ) {
    keepPrivate(response);
    HttpSession session = request.getSession();
    if (!bindingResult.hasErrors()) {
      checkPasswords(form, bindingResult);
    }
    if (bindingResult.hasErrors()) {
      return resetView(model, session, response);
    }
    if (!recoverPasswordService.resetPassword(tokenIn(session), form.getNewPassword())) {
      return expiredView(response);
    }
    session.removeAttribute(TOKEN_ATTRIBUTE);
    if (LoginRedirects.isSignedIn(authentication)) {
      // La sesión que había en este navegador se cierra acá, para que se vea el login y no el aviso
      // de sesión cortada. Sin sesión iniciada no se toca: otra pestaña con el mismo form la
      // necesita para enterarse de que el link ya se usó.
      new SecurityContextLogoutHandler().logout(request, response, authentication);
      OpenSessionMark.clear(request, response);
    }
    return "redirect:/auth/login?reset=true";
  }

  private static void checkPasswords(ResetPasswordRequest form, BindingResult bindingResult) {
    String password = form.getNewPassword();
    if (password.getBytes(StandardCharsets.UTF_8).length > MAX_PASSWORD_BYTES) {
      bindingResult.rejectValue(
        "newPassword",
        null,
        "La contraseña nueva es demasiado larga: usá hasta 72 caracteres, sin acentos ni emojis"
      );
    } else if (!password.equals(form.getConfirmPassword())) {
      bindingResult.rejectValue("confirmPassword", null, "Las contraseñas no coinciden");
    }
  }

  /** El form, o el aviso de link vencido si el que abrió esta sesión ya no sirve. */
  private String resetView(Model model, HttpSession session, HttpServletResponse response) {
    Optional<String> account = recoverPasswordService.accountOf(tokenIn(session));
    if (account.isEmpty()) {
      return expiredView(response);
    }
    model.addAttribute("accountEmail", account.get());
    return RESET_VIEW;
  }

  private static String expiredView(HttpServletResponse response) {
    response.setStatus(HttpServletResponse.SC_GONE);
    return EXPIRED_VIEW;
  }

  private static String tokenIn(HttpSession session) {
    return (String) session.getAttribute(TOKEN_ATTRIBUTE);
  }

  private static void keepPrivate(HttpServletResponse response) {
    response.setHeader("Referrer-Policy", "no-referrer");
    response.setHeader(HttpHeaders.CACHE_CONTROL, "no-store");
  }
}
