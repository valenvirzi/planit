package com.valhalla.presentation.user;

import static com.valhalla.presentation.shared.SuccessRedirects.confirmed;

import com.valhalla.domain.exception.UserAlreadyExists;
import com.valhalla.domain.plan.PlanService;
import com.valhalla.domain.user.User;
import com.valhalla.domain.user.UserService;
import com.valhalla.infrastructure.security.ProgrammaticSignIn;
import com.valhalla.infrastructure.security.UserSessions;
import com.valhalla.language.Texts;
import com.valhalla.presentation.shared.AdminList;
import com.valhalla.presentation.shared.ListReturn;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import jakarta.servlet.http.HttpSession;
import jakarta.validation.Valid;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.stream.Collectors;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.security.core.Authentication;
import org.springframework.stereotype.Controller;
import org.springframework.ui.ModelMap;
import org.springframework.validation.BindingResult;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.ModelAttribute;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestMethod;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.servlet.ModelAndView;
import org.springframework.web.servlet.mvc.support.RedirectAttributes;

@Controller
@RequestMapping("/admin/users")
public class UserController {

  private static final String VIEW_USERS = "pages/admin/users";
  private static final String VIEW_USER_FORM = "pages/admin/user-form";
  private static final String USERS = "/admin/users";
  private static final String REDIRECT_USERS = "redirect:" + USERS;
  private static final Set<String> ROLES = Set.of("USER", "ADMIN");
  private static final String ATTR_USER_FORM = "userForm";
  private static final String ATTR_USER_ID = "userId";
  private static final String ATTR_IS_EDIT = "isEdit";
  private static final String ATTR_CURRENT_USER_EMAIL = "currentUserEmail";
  private static final String ATTR_GENERATED_PASSWORD = "generatedPassword";
  private static final String ATTR_GENERATED_PASSWORD_EMAIL = "generatedPasswordEmail";

  private final UserService userService;
  private final PlanService planService;
  private final UserSessions userSessions;
  private final ProgrammaticSignIn programmaticSignIn;

  @Autowired
  public UserController(
    UserService userService,
    PlanService planService,
    UserSessions userSessions,
    ProgrammaticSignIn programmaticSignIn
  ) {
    this.userService = userService;
    this.planService = planService;
    this.userSessions = userSessions;
    this.programmaticSignIn = programmaticSignIn;
  }

  /** De dónde se vino, para que las vistas lo reenvíen; en el listado lo pisa su propia query. */
  @ModelAttribute(ListReturn.PARAM)
  String from(@RequestParam(name = ListReturn.PARAM, required = false) String from) {
    return ListReturn.valid(from);
  }

  /** Los filtros se leen de forma tolerante: uno desconocido no filtra. */
  @GetMapping
  public ModelAndView listUsers(
    Authentication authentication,
    @RequestParam(name = "q", required = false) String query,
    @RequestParam(required = false) String role,
    @RequestParam(required = false) String status,
    @RequestParam(required = false) String page
  ) {
    String knownRole = role != null && ROLES.contains(role) ? role : null;
    Boolean active = AdminList.flag(status, "active", "inactive");
    Map<String, String> filters = new LinkedHashMap<>();
    filters.put("q", query);
    filters.put("role", knownRole);
    filters.put("status", active == null ? null : status);
    AdminList<User> list = new AdminList<>(
      USERS,
      filters,
      userService.search(query, knownRole, active, AdminList.pageNumber(page), AdminList.PAGE_SIZE)
    );
    Map<String, Object> model = new ModelMap();
    model.put("list", list);
    model.put(ListReturn.PARAM, list.from());
    model.put(ATTR_CURRENT_USER_EMAIL, authentication.getName());
    model.put("deactivationWarnings", deactivationWarnings(list.items()));
    return new ModelAndView(VIEW_USERS, model);
  }

  /** Lo que pasa al desactivar cada cuenta de la página, con una sola consulta para todas. */
  private Map<UUID, String> deactivationWarnings(List<User> users) {
    List<UUID> ids = users.stream().map(User::getId).toList();
    Map<UUID, Long> listedPlans = planService
      .getPublicPlansByAdministrators(ids)
      .stream()
      .collect(
        Collectors.groupingBy(plan -> plan.getAdministrator().getId(), Collectors.counting())
      );
    return ids
      .stream()
      .collect(
        Collectors.toMap(
          id -> id,
          id -> UserDeactivationTexts.warning(listedPlans.getOrDefault(id, 0L))
        )
      );
  }

  @GetMapping("/new")
  public ModelAndView showNewUserForm() {
    Map<String, Object> model = new ModelMap();
    model.put(ATTR_USER_FORM, new EditUserRequest());
    model.put(ATTR_IS_EDIT, false);
    return new ModelAndView(VIEW_USER_FORM, model);
  }

  @PostMapping
  public ModelAndView createUser(
    @Valid @ModelAttribute(ATTR_USER_FORM) EditUserRequest userForm,
    BindingResult bindingResult,
    RedirectAttributes redirectAttributes
  ) {
    if (bindingResult.hasErrors()) {
      return renderForm(userForm, null);
    }
    String password = userService.generatePassword();
    try {
      userService.create(
        userForm.getEmail(),
        password,
        userForm.getRole(),
        userForm.getFirstName(),
        userForm.getLastName()
      );
    } catch (UserAlreadyExists e) {
      bindingResult.rejectValue("email", "email.taken", Texts.get("auth.register.taken"));
      return renderForm(userForm, null);
    }
    redirectAttributes.addFlashAttribute(ATTR_GENERATED_PASSWORD, password);
    redirectAttributes.addFlashAttribute(ATTR_GENERATED_PASSWORD_EMAIL, userForm.getEmail());
    return confirmed(REDIRECT_USERS, Texts.get("admin.users.created"));
  }

  @GetMapping("/{id}/edit")
  public ModelAndView showEditUserForm(@PathVariable UUID id) {
    User user = userService.findById(id);
    Map<String, Object> model = new ModelMap();
    model.put(
      ATTR_USER_FORM,
      new EditUserRequest(user.getEmail(), user.getRole(), user.getFirstName(), user.getLastName())
    );
    model.put(ATTR_USER_ID, id);
    model.put(ATTR_IS_EDIT, true);
    return new ModelAndView(VIEW_USER_FORM, model);
  }

  @RequestMapping(value = "/{id}", method = { RequestMethod.POST, RequestMethod.PUT })
  public ModelAndView updateUser(
    @PathVariable UUID id,
    @Valid @ModelAttribute(ATTR_USER_FORM) EditUserRequest userForm,
    BindingResult bindingResult,
    Authentication authentication,
    HttpServletRequest request,
    HttpServletResponse response
  ) {
    if (bindingResult.hasErrors()) {
      return renderForm(userForm, id);
    }
    User user = userService.findById(id);
    String email = user.getEmail();
    boolean sameAccess =
      email.equals(userForm.getEmail()) && user.getRole().equals(userForm.getRole());
    try {
      userService.update(
        id,
        userForm.getEmail(),
        userForm.getRole(),
        userForm.getFirstName(),
        userForm.getLastName()
      );
    } catch (UserAlreadyExists e) {
      bindingResult.rejectValue("email", "email.taken", Texts.get("auth.register.taken"));
      return renderForm(userForm, id);
    }
    if (!sameAccess) {
      // Las sesiones abiertas llevan el correo y el rol de antes.
      closeSessions(email, authentication, request.getSession());
      if (email.equals(authentication.getName())) {
        programmaticSignIn.signIn(userForm.getEmail(), request, response);
      }
    }
    return confirmed(ListReturn.to(REDIRECT_USERS), Texts.get("admin.users.updated"));
  }

  @RequestMapping(value = "/{id}/deactivate", method = { RequestMethod.POST, RequestMethod.PUT })
  public ModelAndView deactivateUser(@PathVariable UUID id) {
    String email = userService.findById(id).getEmail();
    long listedPlans = planService.getPublicPlansByAdministrators(List.of(id)).size();
    userService.deactivate(id);
    // Con la baja ya guardada: antes, un login en el medio dejaría una sesión nueva abierta.
    userSessions.closeAllOf(email);
    return confirmed(ListReturn.to(REDIRECT_USERS), UserDeactivationTexts.done(listedPlans));
  }

  @RequestMapping(value = "/{id}/activate", method = { RequestMethod.POST, RequestMethod.PUT })
  public ModelAndView activateUser(@PathVariable UUID id) {
    userService.activate(id);
    return confirmed(ListReturn.to(REDIRECT_USERS), Texts.get("admin.users.activated"));
  }

  @RequestMapping(
    value = "/{id}/rotate-password",
    method = { RequestMethod.POST, RequestMethod.PUT }
  )
  public ModelAndView rotatePassword(
    @PathVariable UUID id,
    RedirectAttributes redirectAttributes,
    Authentication authentication,
    HttpSession session
  ) {
    User user = userService.findById(id);
    String newPassword = userService.rotatePassword(id);
    closeSessions(user.getEmail(), authentication, session);
    redirectAttributes.addFlashAttribute(ATTR_GENERATED_PASSWORD, newPassword);
    redirectAttributes.addFlashAttribute(ATTR_GENERATED_PASSWORD_EMAIL, user.getEmail());
    return new ModelAndView(ListReturn.to(REDIRECT_USERS));
  }

  @RequestMapping(value = "/{id}/delete", method = { RequestMethod.POST, RequestMethod.DELETE })
  public ModelAndView deleteUser(@PathVariable UUID id) {
    String email = userService.findById(id).getEmail();
    userService.delete(id);
    userSessions.closeAllOf(email);
    return confirmed(ListReturn.to(REDIRECT_USERS), Texts.get("admin.users.deleted"));
  }

  /** Cierra la cuenta en todos lados. Si es la del admin que hizo el cambio, acá sigue abierta. */
  private void closeSessions(String email, Authentication authentication, HttpSession session) {
    if (email.equals(authentication.getName())) {
      userSessions.closeOthersOf(email, session.getId());
    } else {
      userSessions.closeAllOf(email);
    }
  }

  /**
   * El formulario otra vez, con lo que el admin ya había escrito y el error en cada campo. Se resuelve acá y no en
   * GlobalExceptionHandler porque una vista que sale de un {@code @ExceptionHandler} no recibe los
   * {@code @ModelAttribute} del navbar: perdía los datos cargados y mostraba el menú de usuario.
   *
   * @param id el usuario que se edita, o null cuando es un alta
   */
  private ModelAndView renderForm(EditUserRequest form, UUID id) {
    Map<String, Object> model = new ModelMap();
    model.put(ATTR_USER_FORM, form);
    model.put(ATTR_IS_EDIT, id != null);
    if (id != null) {
      model.put(ATTR_USER_ID, id);
    }
    return new ModelAndView(VIEW_USER_FORM, model);
  }
}
