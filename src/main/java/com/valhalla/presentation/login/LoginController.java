package com.valhalla.presentation.login;

import com.valhalla.domain.exception.UserAlreadyExists;
import com.valhalla.domain.login.LoginService;
import com.valhalla.language.Texts;
import com.valhalla.presentation.shared.ClosedSession;
import com.valhalla.presentation.shared.DeactivatedAccount;
import com.valhalla.presentation.shared.LoginEmail;
import com.valhalla.presentation.shared.LoginRedirects;
import com.valhalla.presentation.shared.NewUserRequest;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import jakarta.servlet.http.HttpSession;
import jakarta.validation.Valid;
import java.util.Map;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.security.core.Authentication;
import org.springframework.stereotype.Controller;
import org.springframework.ui.ModelMap;
import org.springframework.validation.BindingResult;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.ModelAttribute;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.servlet.ModelAndView;

@Controller
public class LoginController {

  private static final String VIEW_LOGIN = "pages/auth/login";
  private static final String VIEW_NEW_USER = "pages/auth/new-user";
  private static final String VIEW_HOME = "pages/home";
  private static final String REDIRECT_LOGIN = "redirect:/admin/login";
  private static final String ATTR_NEW_USER_DATA = "newUserData";
  private static final String ATTR_LOGIN_TIME = "loginTime";

  private final LoginService loginService;

  @Autowired
  public LoginController(LoginService loginService) {
    this.loginService = loginService;
  }

  @RequestMapping("/admin")
  public ModelAndView adminIndex() {
    return new ModelAndView(REDIRECT_LOGIN);
  }

  @GetMapping("/admin/login")
  public ModelAndView showLogin(
    @RequestParam(value = "error", required = false) String error,
    @RequestParam(value = LoginRedirects.DESTINATION_PARAM, required = false) String redirect,
    Authentication authentication,
    HttpServletRequest request,
    HttpServletResponse response
  ) {
    // Con sesión activa el formulario no tiene nada que ofrecer: el navbar ya oculta el link de
    // login, así que sin este redirect la página pedía iniciar sesión con una ya iniciada.
    // SecurityConfig deja /admin/login en permitAll porque tiene que abrirse sin sesión; el corte
    // va acá. ?error y ?logout llegan sin sesión, así que los dos casos siguen renderizando.
    if (LoginRedirects.isSignedIn(authentication)) {
      return new ModelAndView(
        LoginRedirects.viewOf(LoginRedirects.afterLogin(redirect, authentication))
      );
    }
    Map<String, Object> model = new ModelMap();
    boolean deactivated = DeactivatedAccount.take(request);
    if (deactivated || error != null) {
      // Spring Security redirects here with ?error=true on failed login.
      // The view's Vue error alert reads ${error}.
      model.put("error", Texts.get(deactivated ? "auth.login.deactivated" : "auth.login.wrong"));
    }
    model.put("email", LoginEmail.take(request));
    model.put("sessionClosed", ClosedSession.take(request, response));
    // La página de admin que se abrió sin sesión: el form la reenvía y el login vuelve a ella.
    if (LoginRedirects.isSafeInternalPath(redirect)) {
      model.put("destination", redirect);
    }
    return new ModelAndView(VIEW_LOGIN, model);
  }

  @GetMapping("/admin/new-user")
  public ModelAndView showNewUser() {
    Map<String, Object> model = new ModelMap();
    model.put(ATTR_NEW_USER_DATA, new NewUserRequest());
    return new ModelAndView(VIEW_NEW_USER, model);
  }

  @PostMapping("/admin/register")
  public ModelAndView register(
    @Valid @ModelAttribute(ATTR_NEW_USER_DATA) NewUserRequest newUserData,
    BindingResult bindingResult
  ) {
    if (bindingResult.hasErrors()) {
      return renderNewUserWithError(newUserData);
    }
    try {
      loginService.register(
        newUserData.getEmail(),
        newUserData.getPassword(),
        newUserData.getFirstName(),
        newUserData.getLastName()
      );
      return new ModelAndView(REDIRECT_LOGIN);
    } catch (UserAlreadyExists e) {
      return renderNewUserWithError(newUserData, "Ese correo ya está registrado.");
    }
  }

  @GetMapping("/admin/home")
  public ModelAndView showHome(HttpSession httpSession) {
    Map<String, Object> model = new ModelMap();
    model.put(ATTR_LOGIN_TIME, httpSession.getAttribute(ATTR_LOGIN_TIME));
    return new ModelAndView(VIEW_HOME, model);
  }

  private ModelAndView renderNewUserWithError(NewUserRequest newUserData) {
    return renderNewUserWithError(
      newUserData,
      "Revisá los datos del usuario: hay campos vacíos o inválidos."
    );
  }

  private ModelAndView renderNewUserWithError(NewUserRequest newUserData, String message) {
    Map<String, Object> model = new ModelMap();
    model.put(ATTR_NEW_USER_DATA, newUserData);
    model.put("error", message);
    return new ModelAndView(VIEW_NEW_USER, model);
  }
}
