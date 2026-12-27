package com.valhalla.presentation.auth;

import com.valhalla.domain.exception.PlanNotFoundException;
import com.valhalla.domain.exception.UserAlreadyExists;
import com.valhalla.domain.login.LoginService;
import com.valhalla.domain.plan.Plan;
import com.valhalla.domain.plan.PlanService;
import com.valhalla.infrastructure.security.ProgrammaticSignIn;
import com.valhalla.language.Texts;
import com.valhalla.presentation.shared.ClosedSession;
import com.valhalla.presentation.shared.DeactivatedAccount;
import com.valhalla.presentation.shared.LoginEmail;
import com.valhalla.presentation.shared.LoginRedirects;
import com.valhalla.presentation.shared.RegisterRequest;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import jakarta.validation.Valid;
import java.util.UUID;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.security.core.Authentication;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.validation.BindingResult;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.ModelAttribute;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;

@Controller
@RequestMapping("/auth")
public class AuthController {

  private static final String LOGIN_VIEW = "pages/auth/user/login";
  private static final String REGISTER_VIEW = "pages/auth/user/register";

  /**
   * El destino que deja un plan compartido, con la acción que se había elegido en él (la arman los
   * CTAs sin sesión de pages/plans/public.html y components/feed-cards.html). Cualquier otro query
   * string sigue siendo ese plan, sin acción.
   */
  private static final Pattern SHARED_PLAN_PATH = Pattern.compile(
    "/plans/([0-9a-f]{8}(?:-[0-9a-f]{4}){3}-[0-9a-f]{12})/public(?:\\?intent=(join|clone)|\\?.*)?"
  );

  private final LoginService loginService;
  private final ProgrammaticSignIn programmaticSignIn;
  private final PlanService planService;

  @Autowired
  public AuthController(
    LoginService loginService,
    ProgrammaticSignIn programmaticSignIn,
    PlanService planService
  ) {
    this.loginService = loginService;
    this.programmaticSignIn = programmaticSignIn;
    this.planService = planService;
  }

  // --- LOGIN ---
  @GetMapping("/login")
  public String showLoginForm(
    @RequestParam(value = "error", required = false) String error,
    @RequestParam(value = "redirect", required = false) String redirect,
    Model model,
    Authentication authentication,
    HttpServletRequest httpRequest,
    HttpServletResponse httpResponse
  ) {
    // Mismo corte que /admin/login: con sesión activa el formulario no ofrece nada. La regla y el
    // destino son compartidos con el handler de login exitoso, así que las dos páginas de login
    // llevan a donde llevaría un login.
    if (LoginRedirects.isSignedIn(authentication)) {
      return LoginRedirects.viewOf(LoginRedirects.afterLogin(redirect, authentication));
    }
    model.addAttribute("error", "true".equals(error));
    model.addAttribute("email", LoginEmail.take(httpRequest));
    model.addAttribute("sessionClosed", ClosedSession.take(httpRequest, httpResponse));
    model.addAttribute(
      "accountDeactivated",
      DeactivatedAccount.take(httpRequest) ? Texts.get("auth.login.deactivated") : null
    );
    addDestination(model, redirect);
    return LOGIN_VIEW;
  }

  // --- REGISTRO ---
  @GetMapping("/register")
  public String showRegisterForm(
    @RequestParam(value = "redirect", required = false) String redirect,
    Model model
  ) {
    model.addAttribute("registerRequest", new RegisterRequest());
    return registerView(model, redirect);
  }

  @PostMapping("/register")
  public String handleRegister(
    @Valid @ModelAttribute("registerRequest") RegisterRequest request,
    BindingResult bindingResult,
    @RequestParam(value = "redirect", required = false) String redirect,
    Model model,
    HttpServletRequest httpRequest,
    HttpServletResponse httpResponse
  ) {
    if (bindingResult.hasErrors()) {
      return registerView(model, redirect);
    }

    if (!request.getPassword().equals(request.getConfirmPassword())) {
      bindingResult.rejectValue(
        "confirmPassword",
        null,
        Texts.get("auth.register.repeat-password.mismatch")
      );
      return registerView(model, redirect);
    }

    try {
      loginService.register(
        request.getEmail(),
        request.getPassword(),
        request.getFirstName(),
        request.getLastName()
      );
      // Crear la cuenta no es sólo crearla: quien se registra queda adentro en el mismo paso, y
      // el destino lo decide la misma regla que a un login normal (LoginRedirects), no uno nuevo:
      // la página desde la que vino, o la landing.
      Authentication authentication = programmaticSignIn.signIn(
        request.getEmail(),
        httpRequest,
        httpResponse
      );
      return LoginRedirects.viewOf(LoginRedirects.afterLogin(redirect, authentication));
    } catch (UserAlreadyExists e) {
      model.addAttribute("errorMessage", Texts.get("auth.register.taken"));
      // El aviso ofrece iniciar sesión: la página de login lo va a traer escrito.
      LoginEmail.remember(httpRequest, request.getEmail());
      return registerView(model, redirect);
    }
  }

  // --- DESTINO ---

  /** El form de registro, vacío o con errores: el destino y su aviso van siempre. */
  private String registerView(Model model, String redirect) {
    addDestination(model, redirect);
    return REGISTER_VIEW;
  }

  /**
   * A dónde vuelve quien entra o se registra: {@code destination} lo reenvían el form y los links
   * entre las dos páginas (navbar incluido). Si es un plan compartido, además se le explica por qué
   * está acá (components/plan-notice.html).
   *
   * <p>De un plan privado sólo sale que lo es: ni el nombre llega al model. Uno que no existe no
   * lleva aviso ni error, porque todavía se puede entrar.
   */
  private void addDestination(Model model, String redirect) {
    if (!LoginRedirects.isSafeInternalPath(redirect)) {
      return;
    }
    model.addAttribute("destination", redirect);
    Matcher sharedPlan = SHARED_PLAN_PATH.matcher(redirect);
    if (!sharedPlan.matches()) {
      return;
    }
    try {
      Plan plan = planService.getSharedPlan(UUID.fromString(sharedPlan.group(1)), null);
      model.addAttribute("planIsPrivate", !plan.getIsPublic());
      if (plan.getIsPublic()) {
        model.addAttribute("planName", plan.getName());
        model.addAttribute("planIntent", sharedPlan.group(2));
      }
    } catch (PlanNotFoundException unknownPlan) {
      return;
    }
  }
}
